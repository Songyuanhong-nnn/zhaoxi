package com.zhaoxi.app.update

import android.app.job.JobParameters
import android.app.job.JobService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** 系统 JobScheduler 回调的后台自动更新服务（周期 24 小时、仅 Wi-Fi/非计量网络下执行）。 */
class BackgroundUpdateJobService : JobService() {
    private val jobScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var activeJob: kotlinx.coroutines.Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        activeJob = jobScope.launch {
            var completed = false
            try {
                BackgroundUpdateScheduler.runOnce(applicationContext, force = false)
                completed = true
            } catch (_: Exception) {
                completed = false
            } finally {
                jobFinished(params, !completed)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        activeJob?.cancel()
        return false
    }

    override fun onDestroy() {
        jobScope.cancel()
        super.onDestroy()
    }
}
