package com.zhaoxi.app.crash

import android.content.Context
import com.zhaoxi.app.device.DeviceInfo
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 崩溃现场诊断记录器（不拦截重启、不循环自启，记录后交给系统默认处理）：
 * 鸿蒙/小米等系统偶发闪退时把堆栈与设备系统信息落到本机私有目录，用户可在「问题反馈」一键附带提交。
 */
object CrashGuard {
    private const val FILE_NAME = "crash_last.txt"
    private const val MAX_CHARS = 30_000

    @Volatile private var installed = false

    fun install(ctx: Context) {
        if (installed) return
        synchronized(this) {
            if (installed) return
            val appCtx = ctx.applicationContext
            val prev = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, err ->
                try {
                    val text = buildString {
                        append("time=").append(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())).append('\n')
                        append("device=").append(DeviceInfo.summary(appCtx)).append('\n')
                        append("thread=").append(thread.name).append('\n')
                        append(err.stackTraceToString())
                    }.take(MAX_CHARS)
                    File(appCtx.filesDir, FILE_NAME).writeText(text, Charsets.UTF_8)
                } catch (_: Throwable) {
                    // 记录失败也不能阻止系统默认崩溃处理
                }
                prev?.uncaughtException(thread, err) ?: run {
                    android.os.Process.killProcess(android.os.Process.myPid())
                    kotlin.system.exitProcess(10)
                }
            }
            installed = true
        }
    }

    fun lastCrash(ctx: Context): String? = runCatching {
        val f = File(ctx.applicationContext.filesDir, FILE_NAME)
        if (!f.isFile) return@runCatching null
        if (System.currentTimeMillis() - f.lastModified() > 14L * 24 * 3600 * 1000) return@runCatching null
        f.readText(Charsets.UTF_8).take(MAX_CHARS)
    }.getOrNull()

    fun clearCrash(ctx: Context) {
        runCatching { File(ctx.applicationContext.filesDir, FILE_NAME).delete() }
    }
}
