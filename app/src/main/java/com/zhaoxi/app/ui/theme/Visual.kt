package com.zhaoxi.app.ui.theme

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.SmokeFree
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

data class HabitIconOption(val key: String, val label: String)

val habitIconOptions = listOf(
    HabitIconOption("study", "学习"),
    HabitIconOption("fitness", "锻炼"),
    HabitIconOption("quit", "戒瘾"),
    HabitIconOption("sleep", "早睡"),
    HabitIconOption("water", "饮水"),
    HabitIconOption("mind", "冥想"),
    HabitIconOption("code", "编程"),
    HabitIconOption("create", "创作")
)

val habitPalette = listOf("#0E9B82", "#FF6B4A", "#6C63FF", "#E89A1C", "#2F6FED", "#D65DB1", "#3B7A57")

fun habitIcon(key: String): ImageVector = when (key) {
    "fitness" -> Icons.Rounded.FitnessCenter
    "quit" -> Icons.Rounded.SmokeFree
    "sleep" -> Icons.Rounded.Bedtime
    "water" -> Icons.Rounded.WaterDrop
    "mind" -> Icons.Rounded.SelfImprovement
    "code" -> Icons.Rounded.Code
    "create" -> Icons.Rounded.Brush
    else -> Icons.Rounded.MenuBook
}

fun badgeIcon(key: String): ImageVector = when (key) {
    "flash" -> Icons.Rounded.Bolt
    "week" -> Icons.Rounded.DateRange
    "leaf" -> Icons.Rounded.Spa
    "calendar" -> Icons.Rounded.CalendarMonth
    "fire" -> Icons.Rounded.LocalFireDepartment
    "medal" -> Icons.Rounded.WorkspacePremium
    "tree" -> Icons.Rounded.Park
    "trophy" -> Icons.Rounded.EmojiEvents
    "mountain" -> Icons.Rounded.Landscape
    "diamond" -> Icons.Rounded.Diamond
    "crown" -> Icons.Rounded.WorkspacePremium
    else -> Icons.Rounded.WbSunny
}

fun parseHex(hex: String, fallback: Color = Teal): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)
