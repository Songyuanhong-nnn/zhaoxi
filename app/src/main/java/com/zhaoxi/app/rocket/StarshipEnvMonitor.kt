package com.zhaoxi.app.rocket

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Android 网络环境采集器与系统设置跳转辅助。
 * 说明（系统权限边界）：普通 Android 应用无法替用户直接开启飞行模式或关闭移动数据（系统签名权限），
 * 本模块做的是「权威状态读取 + 跳系统设置面板引导 + 秒级硬巡检」；任何一项未达标在起飞前禁止点火，
 * 起飞后持续违规超过宽限则触发返回舱伞降中止。
 */
object StarshipEnvMonitor {
    fun read(ctx: Context): RocketFlightLogic.NetworkEnv {
        val appCtx = ctx.applicationContext
        val airplane = runCatching { Settings.Global.getInt(appCtx.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1 }.getOrDefault(false)
        val wifi = runCatching {
            val wm = appCtx.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager
            wm.isWifiEnabled
        }.getOrDefault(false)
        val cellular = readCellularOn(appCtx, airplane)
        val bt = readBluetoothOn(appCtx)
        return RocketFlightLogic.NetworkEnv(airplane, wifi, cellular, bt)
    }

    private fun readBluetoothOn(ctx: Context): Boolean = runCatching {
        val adapter = BluetoothAdapter.getDefaultAdapter() ?: return false
        if (Build.VERSION.SDK_INT >= 31 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            return false
        }
        adapter.isEnabled
    }.getOrDefault(false)

    /**
     * 移动数据开启判定：
     * - 有 READ_PHONE_STATE 权限时直接读 TelephonyManager.isDataEnabled（精确开关状态）；
     * - 无该权限时（不强制索取电话权限）按当前是否存在可用蜂窝网络（TRANSPORT_CELLULAR 且 NET_CAPABILITY_INTERNET）判定：
     *   飞行模式开启后蜂窝网络断链判 false；若用户手动在飞行模式内重开数据或关飞行模式恢复蜂窝，立即判 true 触发违规。
     */
    private fun readCellularOn(ctx: Context, airplaneOn: Boolean): Boolean = runCatching {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) {
            val tm = ctx.getSystemService(Context.TELEPHONY_SERVICE) as? android.telephony.TelephonyManager
            if (tm != null) {
                val dataEnabled = if (Build.VERSION.SDK_INT >= 26) tm.isDataEnabled else true
                if (!dataEnabled) return false
            }
        }
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val active = cm.activeNetwork
        val caps = active?.let { cm.getNetworkCapabilities(it) }
        if (caps != null) {
            val hasCellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
            val hasInternetCap = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            if (hasCellular && hasInternetCap) return true
        }
        // 非活动网络但蜂窝网络已连接（多网络并存场景）
        if (Build.VERSION.SDK_INT >= 21) {
            for (n in cm.allNetworks) {
                val c = cm.getNetworkCapabilities(n) ?: continue
                if (c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                    return true
                }
            }
        }
        false
    }.getOrDefault(false)

    /** 注册系统飞行模式与 WiFi 开关广播监听：变化时立即回调触发重组重检。 */
    fun registerStateReceiver(ctx: Context, onChange: () -> Unit): () -> Unit {
        val active = AtomicBoolean(true)
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (active.get()) onChange()
            }
        }
        val filter = android.content.IntentFilter().apply {
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            addAction(android.net.wifi.WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction(ConnectivityManager.CONNECTIVITY_ACTION)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            else ctx.registerReceiver(receiver, filter)
        }
        return {
            active.set(false)
            runCatching { ctx.unregisterReceiver(receiver) }
        }
    }

    fun openAirplaneModeSettings(ctx: Context) {
        runCatching { ctx.startActivity(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun openWifiSettings(ctx: Context) {
        runCatching {
            val intent = if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_WIFI) else Intent(Settings.ACTION_WIFI_SETTINGS)
            ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /** 请求开启蓝牙的系统确认 Intent（弹窗由 com.android.systemui 显示，星舰强制模式已将其列入临时白名单）。 */
    fun bluetoothEnableIntent(): Intent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
}
