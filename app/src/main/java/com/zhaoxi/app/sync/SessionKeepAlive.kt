package com.zhaoxi.app.sync

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/**
 * 登录保持定时器（每 12 小时触发一次轻量检查，真正的令牌续期由 CloudAuth.keepAliveNow 判断，无需精确闹钟权限）。
 * 配合 60 天以上的刷新令牌滑动有效期与启动时主动续期，实现邮箱登录一次后 1～2 个月免密使用。
 */
object SessionKeepAlive {
    private const val ACTION_KEEPALIVE = "com.zhaoxi.app.action.SESSION_KEEPALIVE"

    fun schedule(ctx: Context) {
        runCatching {
            val am = ctx.applicationContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(ctx.applicationContext, SessionKeepAliveReceiver::class.java).apply { action = ACTION_KEEPALIVE }
            val pi = PendingIntent.getBroadcast(
                ctx.applicationContext, 918273, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            // 6 小时后首检，之后每 12 小时一次（非精确闹钟省电）
            am.setInexactRepeating(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + 6 * 3600 * 1000L,
                12 * 3600 * 1000L,
                pi
            )
        }
    }

    fun runOnceBlocking(ctx: Context) {
        runBlocking(Dispatchers.IO) {
            runCatching { CloudAuth.keepAliveNow(ctx.applicationContext) }
        }
    }
}

class SessionKeepAliveReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pending = goAsync()
        Thread {
            try {
                SessionKeepAlive.runOnceBlocking(context)
            } finally {
                runCatching { pending.finish() }
            }
        }.start()
    }
}
