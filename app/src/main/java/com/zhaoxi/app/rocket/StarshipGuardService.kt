package com.zhaoxi.app.rocket

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.zhaoxi.app.focus.FocusEngine
import com.zhaoxi.app.focus.FocusOverlay

/**
 * 星舰在飞任务存活监听服务（非前台常驻服务，仅起飞时启动、抵达/中止/作废即停止）：
 * 用户在系统最近任务列表把朝夕划掉（后台被删）时触发 onTaskRemoved：
 * 标记 taskRemoved 持久化、终止专注引擎并收起拦截悬浮窗；本金不返还、回报不发放。
 */
class StarshipGuardService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val snap = StarshipFlightGuard.readSnapshot(applicationContext)
        if (snap == null || !snap.active) {
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        runCatching {
            StarshipFlightGuard.markTaskRemoved(applicationContext)
            if (FocusEngine.running) FocusEngine.abandon()
            FocusOverlay.hide()
        }
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }
}
