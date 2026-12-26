package com.zhaoxi.app.ui.components

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

data class PermissionState(
    val notifications: Boolean = false,
    val exactAlarm: Boolean = false,
    val batteryUnrestricted: Boolean = false
) {
    val allReady: Boolean get() = notifications && exactAlarm && batteryUnrestricted
    val readyCount: Int get() = listOf(notifications, exactAlarm, batteryUnrestricted).count { it }
}

fun notificationsAllowed(context: Context): Boolean {
    if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
    return true
}

fun exactAlarmAllowed(context: Context): Boolean {
    val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
}

fun batteryUnrestricted(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}

fun readPermissionState(context: Context): PermissionState = PermissionState(
    notifications = notificationsAllowed(context),
    exactAlarm = exactAlarmAllowed(context),
    batteryUnrestricted = batteryUnrestricted(context)
)

fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }.onFailure { openAppDetailsSettings(context) }
}

fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure { openAppDetailsSettings(context) }
    } else {
        openAppDetailsSettings(context)
    }
}

fun openBatterySettings(context: Context) {
    val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(direct) }.onFailure {
        val list = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(list) }.onFailure { openAppDetailsSettings(context) }
    }
}

fun openAppDetailsSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

// ------------------------------------------------------------ 首次引导标记

private const val PREFS_UI = "zhaoxi_ui_flags"
private const val KEY_ONBOARDING_DONE = "onboarding_done_v2"
private const val KEY_NOTIFICATION_ASKED = "notification_asked"

fun isOnboardingDone(context: Context): Boolean =
    context.getSharedPreferences(PREFS_UI, Context.MODE_PRIVATE).getBoolean(KEY_ONBOARDING_DONE, false)

fun setOnboardingDone(context: Context) {
    context.getSharedPreferences(PREFS_UI, Context.MODE_PRIVATE).edit().putBoolean(KEY_ONBOARDING_DONE, true).apply()
}

fun notificationsAskedBefore(context: Context): Boolean =
    context.getSharedPreferences(PREFS_UI, Context.MODE_PRIVATE).getBoolean(KEY_NOTIFICATION_ASKED, false)

fun markNotificationsAsked(context: Context) {
    context.getSharedPreferences(PREFS_UI, Context.MODE_PRIVATE).edit().putBoolean(KEY_NOTIFICATION_ASKED, true).apply()
}
