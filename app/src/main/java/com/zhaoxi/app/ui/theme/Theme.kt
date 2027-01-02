package com.zhaoxi.app.ui.theme

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.data.TaskType
import java.time.LocalDate

// ------------------------------------------------------------------ 色板（浅色 / 深色 / 跟随系统）
// 所有颜色改为计算属性：切换主题时只改 AppTheme.mode，读取颜色的界面自动重组，无需逐页改调用点。
// InkSolid 专门用于「深色底 + 亮字」的反色块（按钮 / 选中态 / 深色卡片），避免暗色下变成亮底亮字。
object AppTheme {
    var mode by mutableStateOf("system")        // system / light / dark
        private set
    var systemDark by mutableStateOf(false)

    val dark: Boolean
        get() = when (mode) {
            "dark" -> true
            "light" -> false
            else -> systemDark
        }

    fun load(context: android.content.Context) {
        val prefs = context.applicationContext.getSharedPreferences("zhaoxi_settings", android.content.Context.MODE_PRIVATE)
        mode = prefs.getString("theme_mode", "system") ?: "system"
        val sys = (context.applicationContext.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        systemDark = sys
    }

    fun save(context: android.content.Context, m: String) {
        mode = if (m == "dark" || m == "light") m else "system"
        context.applicationContext.getSharedPreferences("zhaoxi_settings", android.content.Context.MODE_PRIVATE)
            .edit().putString("theme_mode", mode).apply()
    }
}

private fun pick(light: Color, dark: Color): Color = if (AppTheme.dark) dark else light

val Paper: Color get() = pick(Color(0xFFF7F4EC), Color(0xFF0F1613))
val PaperDeep: Color get() = pick(Color(0xFFEFEADC), Color(0xFF1B2622))
val CardWhite: Color get() = pick(Color(0xFFFFFFFF), Color(0xFF1A2420))
/** v2.7.2 已完成事项卡片底：浅色近白、深色比 CardWhite 更沉，不再是写死白块。 */
val DoneCard: Color get() = pick(Color(0xFFFBFAF5), Color(0xFF141E1A))
val Ink: Color get() = pick(Color(0xFF14231D), Color(0xFFF1EFE5))
val InkSolid: Color get() = pick(Color(0xFF14231D), Color(0xFF283630))
val InkSoft: Color get() = if (com.zhaoxi.app.data.AudienceStore.isElderly) pick(Color(0xFF2A3832), Color(0xFFE3EAE5)) else pick(Color(0xFF5A6660), Color(0xFFB6C2BC))
val InkFaint: Color get() = if (com.zhaoxi.app.data.AudienceStore.isElderly) pick(Color(0xFF3F4E47), Color(0xFFC8D2CC)) else pick(Color(0xFF98A09B), Color(0xFF83918B))
val Pine: Color get() = pick(Color(0xFF1B3A2F), Color(0xFF12261F))
val PineDeep: Color get() = pick(Color(0xFF10241D), Color(0xFF0B1814))
val Moss: Color get() = pick(Color(0xFF2E5A49), Color(0xFF2F5E4C))
val Lime: Color get() = Color(0xFFDDF26B)
val LimeSoft: Color get() = pick(Color(0xFFF0F8C9), Color(0xFF2E3B1C))
val Coral: Color get() = pick(Color(0xFFFF6B4A), Color(0xFFE0563A))
val OnLime: Color = Color(0xFF14231D)
/** 高对比青绿按钮底（固定深青，白字对比度 5.3:1，深浅模式一致清晰）。 */
val TealBtn: Color = Color(0xFF0B7D6A)
/** 高对比珊瑚红按钮底（固定深珊瑚，白字对比度 5.6:1，替代浅珊瑚底配白字）。 */
val CoralBtn: Color = Color(0xFFC93B22)
/** TealSoft 软底专用深/亮字色（浅色 #0A6E5C 对比度 5.9:1，深色 #3AD7B8 对比度 9.4:1）。 */
val TealStrong: Color get() = pick(Color(0xFF0A6E5C), Color(0xFF3AD7B8))
/** CoralSoft 软底专用深/亮字色（浅色 #B82E16 对比度 5.1:1，深色 #FF9B85 对比度 7.6:1）。 */
val CoralStrong: Color get() = pick(Color(0xFFB82E16), Color(0xFFFF9B85))
val CoralDeep: Color get() = Color(0xFFE85535)
val CoralSoft: Color get() = pick(Color(0xFFFFE8E0), Color(0xFF3D241E))
val Sun: Color get() = Color(0xFFFFC857)
val Violet: Color get() = pick(Color(0xFF6C63FF), Color(0xFF7A72FF))
val VioletSoft: Color get() = pick(Color(0xFFECE9FF), Color(0xFF272544))
val Teal: Color get() = pick(Color(0xFF0E9B82), Color(0xFF16A68E))
val TealSoft: Color get() = pick(Color(0xFFDFF5EE), Color(0xFF11332D))
/** VioletSoft 软底专用高对比紫字（浅 #4A3FD6 对比 5.94:1，深 #C9C4FF 对比 8.94:1）。 */
val VioletStrong: Color get() = pick(Color(0xFF4A3FD6), Color(0xFFC9C4FF))
/** AmberSoft 软底专用高对比琥珀字（浅 #8A5300 对比 5.67:1，深 #FFD166 对比 9.26:1）。 */
val AmberStrong: Color get() = pick(Color(0xFF8A5300), Color(0xFFFFD166))
/** InkSolid 深底上的固定浅字（不随深色模式反转，避免深底浅字/浅底浅字）。 */
val InkInverse: Color = Color(0xFFF1EFE5)
val Amber: Color get() = pick(Color(0xFFE89A1C), Color(0xFFD98C1E))
val AmberSoft: Color get() = pick(Color(0xFFFFF1D6), Color(0xFF3B2D16))
val Line: Color get() = if (com.zhaoxi.app.data.AudienceStore.isElderly) pick(Color(0xFFC8C0AE), Color(0xFF4A5C54)) else pick(Color(0xFFE8E2D5), Color(0xFF2C3A35))
val LineSoft: Color get() = pick(Color(0xFFF1EDE3), Color(0xFF222E2A))
/** 周概览「过去的日期」：浅灰底 + 深灰字（浅色）/ 深灰底 + 浅灰字（深色），对比度均 > 4.5:1。 */
val PastBg: Color get() = pick(Color(0xFFEEF0EC), Color(0xFF1F2A26))
val PastFg: Color get() = pick(Color(0xFF52605A), Color(0xFFB4C2BC))

val Display: FontFamily = FontFamily.Serif
val Sans: FontFamily = FontFamily.SansSerif

fun TaskType.color(): Color = when (this) {
    TaskType.MEETING -> Coral
    TaskType.HOMEWORK -> Violet
    TaskType.EXAM -> Color(0xFFD97706)
    TaskType.TRIP -> Color(0xFF0E8F7A)
    TaskType.MEAL -> Color(0xFFC2552B)
    TaskType.MOVIE -> Color(0xFF8A4FBF)
    TaskType.FITNESS -> Color(0xFF1E8A4C)
    TaskType.SHOPPING -> Color(0xFFC97A12)
    TaskType.MEDICAL -> Color(0xFFC63A5A)
    TaskType.ANNIVERSARY -> Color(0xFFC04A9E)
    TaskType.MOVE -> Color(0xFF5C6B7A)
    TaskType.COOK -> Color(0xFFB8731E)
    TaskType.PET -> Color(0xFF3B7A57)
    TaskType.DATE -> Color(0xFFD24B72)
    TaskType.COMMUTE -> Color(0xFF3468B8)
    TaskType.TASK -> Teal
    else -> Teal
}

fun TaskType.softColor(): Color = when (this) {
    TaskType.MEETING -> CoralSoft
    TaskType.HOMEWORK -> VioletSoft
    TaskType.EXAM -> AmberSoft
    TaskType.TASK -> TealSoft
    else -> TealSoft
}

fun TaskType.icon(): ImageVector = when (this) {
    TaskType.MEETING -> Icons.Rounded.Groups
    TaskType.HOMEWORK -> Icons.Rounded.MenuBook
    TaskType.EXAM -> Icons.Rounded.FactCheck
    TaskType.TASK -> Icons.Rounded.TaskAlt
    else -> Icons.Rounded.TaskAlt
}

fun TaskType.gradient(): List<Color> = when (this) {
    TaskType.MEETING -> listOf(Color(0xFFFF8A62), Color(0xFFFF5F49))
    TaskType.HOMEWORK -> listOf(Color(0xFF8B84FF), Color(0xFF5F55F0))
    TaskType.EXAM -> listOf(Color(0xFFF6A93B), Color(0xFFD97706))
    TaskType.TASK -> listOf(Color(0xFF35C4A4), Color(0xFF0B917A))
    else -> listOf(Color(0xFF35C4A4), Color(0xFF0B917A))
}

// 常用日期展示
fun LocalDate.longLabel(today: LocalDate = LocalDate.now()): String {
    val week = when (dayOfWeek.value) {
        1 -> "周一"; 2 -> "周二"; 3 -> "周三"; 4 -> "周四"; 5 -> "周五"; 6 -> "周六"; else -> "周日"
    }
    val prefix = if (year != today.year) "${year}年" else ""
    return "${prefix}${monthValue}月${dayOfMonth}日 · $week"
}

fun LocalDate.shortWeek(): String = when (dayOfWeek.value) {
    1 -> "一"; 2 -> "二"; 3 -> "三"; 4 -> "四"; 5 -> "五"; 6 -> "六"; else -> "日"
}

fun greeting(hour: Int): String = when {
    hour < 5 -> com.zhaoxi.app.ui.AppLang.t("夜深了", "Late night")
    hour < 11 -> com.zhaoxi.app.ui.AppLang.t("早上好", "Good morning")
    hour < 13 -> com.zhaoxi.app.ui.AppLang.t("中午好", "Good afternoon")
    hour < 18 -> com.zhaoxi.app.ui.AppLang.t("下午好", "Good afternoon")
    else -> com.zhaoxi.app.ui.AppLang.t("晚上好", "Good evening")
}

private val ZhaoxiColors: androidx.compose.material3.ColorScheme
    get() = if (AppTheme.dark) darkColorScheme(
        primary = Teal,
        onPrimary = OnLime,
        primaryContainer = TealSoft,
        onPrimaryContainer = Ink,
        secondary = Coral,
        onSecondary = Color.White,
        secondaryContainer = CoralSoft,
        onSecondaryContainer = Ink,
        tertiary = Teal,
        onTertiary = OnLime,
        background = Paper,
        onBackground = Ink,
        surface = CardWhite,
        onSurface = Ink,
        surfaceVariant = PaperDeep,
        onSurfaceVariant = InkSoft,
        surfaceContainerLowest = Paper,
        surfaceContainerLow = PaperDeep,
        surfaceContainer = CardWhite,
        surfaceContainerHigh = PaperDeep,
        surfaceContainerHighest = PaperDeep,
        surfaceTint = Teal,
        surfaceBright = PaperDeep,
        surfaceDim = Paper,
        outline = Line,
        outlineVariant = LineSoft,
        error = Coral,
        onError = Color.White,
        scrim = Color(0xFF000000)
    ) else lightColorScheme(
        primary = InkSolid,
        onPrimary = Color.White,
        primaryContainer = Lime,
        onPrimaryContainer = OnLime,
        secondary = Coral,
        onSecondary = Color.White,
        secondaryContainer = CoralSoft,
        onSecondaryContainer = Ink,
        tertiary = Teal,
        background = Paper,
        onBackground = Ink,
        surface = CardWhite,
        onSurface = Ink,
        surfaceVariant = PaperDeep,
        onSurfaceVariant = InkSoft,
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Paper,
        surfaceContainer = Paper,
        surfaceContainerHigh = PaperDeep,
        surfaceContainerHighest = PaperDeep,
        surfaceTint = InkSolid,
        outline = Line,
        outlineVariant = LineSoft,
        error = CoralDeep
    )

private val ZhaoxiShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(34.dp)
)

private val ZhaoxiTypography: Typography
    get() = Typography(
    bodyLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 23.sp, color = Ink),
    bodyMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 20.sp, color = Ink),
    bodySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 11.5.sp, lineHeight = 16.sp, color = InkSoft),
    titleLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp, color = Ink),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp, color = Ink),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp, color = Ink),
    labelMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 11.5.sp, lineHeight = 16.sp, color = InkSoft)
)

@Composable
fun ZhaoxiTheme(content: @Composable () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) { UiFontScale.load(ctx) }
    val d = androidx.compose.ui.platform.LocalDensity.current
    val scaledDensity = androidx.compose.ui.unit.Density(d.density, d.fontScale * UiFontScale.effectiveFactor)
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides scaledDensity) {
    MaterialTheme(
        colorScheme = ZhaoxiColors,
        typography = ZhaoxiTypography,
        shapes = ZhaoxiShapes,
        content = content
    )
    }
}
