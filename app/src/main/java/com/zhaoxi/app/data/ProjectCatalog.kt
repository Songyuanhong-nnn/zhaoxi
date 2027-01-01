package com.zhaoxi.app.data

/**
 * 可推荐的项目：只保留手机端可用的四个应用（三个内嵌 + 一个原生英语背诵）。
 * （非手机端 / MCP / 脚本类项目不进入推荐，避免推荐列表里出现用不上的东西）
 *
 * embed 说明：
 *  - WEBVIEW：应用内用 WebView 打开（英语新闻、矩阵化简器网页版）
 *  - DOWNLOAD：系统级应用，提供下载入口（悬浮译需要悬浮窗权限）
 */
enum class ProjectEmbed { WEBVIEW, DOWNLOAD, EXTERNAL, NATIVE }

data class ProjectItem(
    val id: String,
    val name: String,
    val tagline: String,
    val detail: String,
    val url: String,
    val embed: ProjectEmbed,
    val badge: String,
    /** 匹配的学历阶段，空表示不限 */
    val stages: List<String> = emptyList(),
    /** 匹配的专业关键词，空表示不限 */
    val majors: List<String> = emptyList(),
    /** 权重，越大越靠前 */
    val weight: Int = 50,
    val colorHex: String = "#0E9B82",
    /** assets 内的本地页面（离线可用）；空表示走远程 url */
    val assetFile: String = "",
    val nameEn: String = "",
    val taglineEn: String = ""
)

object ProjectCatalog {

    /** 手机端三件套：首页显眼位置固定展示。 */
    val all: List<ProjectItem> = listOf(
        ProjectItem(
            id = "matrix",
            name = "矩阵化简器",
            tagline = "独立下载安装",
            detail = "独立小工具 MatrixReducer：行最简形、逐步行变换演示与手写识别。点击后先弹确认窗口，经你确认后才会在应用内下载安装包（不点一下就直接下载），不跳转外部网页。",
            url = "",
            embed = ProjectEmbed.DOWNLOAD,
            badge = "独立下载",
            stages = listOf("大一", "大二"),
            majors = listOf("数学", "理工", "工程", "计算机", "物理", "化学", "生物"),
            weight = 95,
            colorHex = "#6C63FF",
            assetFile = "",
            nameEn = "Matrix Tool",
            taglineEn = "Offline RREF"
        ),
        ProjectItem(
            id = "news",
            name = "每日英语新闻",
            tagline = "每天一篇",
            detail = "内置分级英语短文，配生词与译文；滑到文末并点生词查翻译自动打卡 +5 工分。",
            url = "",
            embed = ProjectEmbed.WEBVIEW,
            badge = "手机版",
            stages = listOf("大一", "大二", "大三", "大四", "研究生"),
            majors = emptyList(),
            weight = 90,
            colorHex = "#E89A1C",
            nameEn = "Daily News",
            taglineEn = "One a day"
        ),
        ProjectItem(
            id = "word",
            name = "英语背诵",
            tagline = "默写 · 闪卡",
            detail = "内置 247 词的英语默写与闪卡：看中文写英文、错词本、词表搜索；还可以用自己的 AI 按主题生成关卡。",
            url = "",
            embed = ProjectEmbed.NATIVE,
            badge = "原生内置",
            stages = listOf("大一", "大二", "大三", "大四", "研究生"),
            majors = emptyList(),
            weight = 92,
            colorHex = "#E0556F",
            nameEn = "Word Studio",
            taglineEn = "Spell · Cards"
        ),
        ProjectItem(
            id = "float",
            name = "悬浮译",
            tagline = "屏幕取词",
            detail = "系统级悬浮窗翻译工具：选中即译，支持整段与单词。需单独安装 APK 并授予「显示在其他应用上层」权限。",
            url = com.zhaoxi.app.util.VaultTokens.F1,
            embed = ProjectEmbed.DOWNLOAD,
            badge = "手机版",
            stages = listOf("大三", "大四", "研究生"),
            majors = listOf("英语", "外语", "翻译", "医学", "生物"),
            weight = 70,
            colorHex = "#0E9B82",
            nameEn = "Float Trans",
            taglineEn = "Screen reading"
        )
    )

    /** Battery Link 独立直下载项（单独引用，不改变历史三件套列表）。 */
    val batteryDownload: ProjectItem = ProjectItem(
        id = "battery_link",
        name = "电量共享",
        tagline = "直接下载安装",
        detail = "Battery Link 电量共享扩展：点击后先弹确认窗口，经你确认后才会在应用内下载安装包并调起安装，不跳转外部网页。",
        url = "",
        embed = ProjectEmbed.DOWNLOAD,
        badge = "App内直下",
        weight = 80,
        colorHex = "#0E9B82",
        nameEn = "Battery Link",
        taglineEn = "Direct download"
    )

    fun byId(id: String): ProjectItem? = all.firstOrNull { it.id == id }

    /**
     * 按身份画像排序三件套：学历命中 +40，专业命中 +30，权重兜底。
     * 大一/大二 → 矩阵化简器在前；大三以上 → 英语新闻与悬浮译在前；
     * 没有填画像时按权重（矩阵 → 英语 → 悬浮译）。
     */
    fun recommend(profile: Profile): List<ProjectItem> {
        if (!profile.filled) return all.sortedByDescending { it.weight }
        return all.sortedByDescending { p ->
            var score = p.weight
            if (p.stages.isEmpty() || profile.stage in p.stages) score += 40
            if (p.majors.isEmpty()) {
                score += 10
            } else if (profile.major.isNotBlank() && p.majors.any { profile.major.contains(it) || it.contains(profile.major) }) {
                score += 30
            }
            score
        }
    }

    /** 三个手机端应用的固定集合（与推荐排序无关，供首页入口使用）。 */
    val featured: List<ProjectItem> = all
}
