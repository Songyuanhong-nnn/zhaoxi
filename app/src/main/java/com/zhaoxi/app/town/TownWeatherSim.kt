package com.zhaoxi.app.town

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 小镇天气可视化模拟覆盖（纯内存，绝不写盘、不污染真实 WeatherService 缓存；重启 App 立即恢复真实天气）：
 * 用于真机/模拟器 E2E 在真实雾天之外也能逐项验证雨、雪、冰雹、大风与雾天提灯效果。
 */
object TownWeatherSim {
    @Volatile
    var overrideVisual: TownWeatherVisual? = null
        private set

    @Volatile
    var overrideLabel: String = ""
        private set

    fun setForTest(visual: TownWeatherVisual?, label: String = "") {
        overrideVisual = visual
        overrideLabel = if (visual == null) "" else label
    }
}

class TownWeatherSimReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_SIM_WEATHER = "com.zhaoxi.app.debug.TOWN_WEATHER_SIM"
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action != ACTION_SIM_WEATHER) return
        if (intent.getBooleanExtra("clear", false)) {
            TownWeatherSim.setForTest(null)
            return
        }
        val code = intent.getIntExtra("code", 0)
        val text = intent.getStringExtra("text") ?: ""
        val wind = intent.getIntExtra("wind", 0)
        TownWeatherSim.setForTest(TownWeatherFx.from(code, text, wind), text)
    }
}
