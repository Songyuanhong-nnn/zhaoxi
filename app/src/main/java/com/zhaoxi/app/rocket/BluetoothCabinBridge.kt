package com.zhaoxi.app.rocket

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.UUID

data class CabinMessage(val from: String, val text: String, val isMine: Boolean, val tsMs: Long = System.currentTimeMillis())
data class PairedCabinDevice(val address: String, val name: String)

/**
 * 舱内蓝牙简报室（自研 RFCOMM 点对点文字通信）：
 * - 在 WiFi 与蜂窝数据全关的情况下，仅靠两台设备的蓝牙射频直连互发舱内鼓励语/简报；
 * - 全部运行在本应用页面内，不需要用户离开强制专注 App；
 * - 使用自研 Service UUID（非任何第三方 App 标识）。
 */
object BluetoothCabinBridge {
    private val SERVICE_UUID: UUID = UUID.fromString("7d3f91c2-58e4-4b6a-9c12-7e5a0b39d481")
    private const val SERVICE_NAME = "ZhaoxiStarshipCabin"

    val messages = mutableStateListOf<CabinMessage>()
    var connectedName by mutableStateOf("")
        private set
    var statusText by mutableStateOf("未连接 · 可与已配对的同伴设备直连")
        private set

    private var serverSocket: BluetoothServerSocket? = null
    private var clientSocket: BluetoothSocket? = null
    private var writer: OutputStreamWriter? = null
    @Volatile private var listening = false

    private fun hasBtPerm(ctx: Context): Boolean =
        android.os.Build.VERSION.SDK_INT < 31 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    fun pairedDevices(ctx: Context): List<PairedCabinDevice> = runCatching {
        if (!hasBtPerm(ctx)) return emptyList()
        val adapter = BluetoothAdapter.getDefaultAdapter() ?: return emptyList()
        adapter.bondedDevices.orEmpty().map { d: BluetoothDevice ->
            PairedCabinDevice(d.address, (if (hasBtPerm(ctx)) d.name else null).orEmpty().ifBlank { d.address.takeLast(6) })
        }.sortedBy { it.name }
    }.getOrDefault(emptyList())

    fun startListening(ctx: Context) {
        if (listening) return
        listening = true
        Thread({
            try {
                if (!hasBtPerm(ctx)) { statusText = "缺少蓝牙连接权限（请在系统应用权限中允许「附近的设备」）"; listening = false; return@Thread }
                val adapter = BluetoothAdapter.getDefaultAdapter() ?: return@Thread
                val srv = adapter.listenUsingRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID)
                serverSocket = srv
                while (listening) {
                    try {
                        val socket = srv.accept() ?: continue
                        attachSocket(ctx, socket, (if (hasBtPerm(ctx)) socket.remoteDevice?.name else null).orEmpty().ifBlank { "同伴星舰" })
                    } catch (_: Exception) {
                        if (!listening) break
                    }
                }
            } catch (e: Exception) {
                statusText = "蓝牙监听未开启：" + (e.message ?: "请确认蓝牙已打开并授予权限").take(40)
                listening = false
            }
        }, "zx-cabin-bt-server").apply { isDaemon = true; start() }
    }

    fun connect(ctx: Context, deviceAddress: String) {
        Thread({
            statusText = "正在通过蓝牙连接同伴星舰…"
            runCatching {
                if (!hasBtPerm(ctx)) throw IllegalStateException("请先授予「附近的设备 / 蓝牙连接」权限")
                val adapter = BluetoothAdapter.getDefaultAdapter() ?: throw IllegalStateException("本机不支持蓝牙")
                runCatching { serverSocket?.close() } // 让监听 accept 让路给主动连接（断开后重启监听）
                val dev = adapter.getRemoteDevice(deviceAddress)
                val sock = dev.createRfcommSocketToServiceRecord(SERVICE_UUID)
                adapter.cancelDiscovery()
                sock.connect()
                attachSocket(ctx, sock, (if (hasBtPerm(ctx)) dev.name else null).orEmpty().ifBlank { deviceAddress.takeLast(6) })
            }.onFailure { e ->
                statusText = "蓝牙连接未成功：" + (e.message ?: "对方未开启舱内监听或距离过远").take(40)
            }
        }, "zx-cabin-bt-client").apply { isDaemon = true; start() }
    }

    @Synchronized
    private fun attachSocket(ctx: Context, sock: BluetoothSocket, peerName: String) {
        runCatching { clientSocket?.close() }
        clientSocket = sock
        writer = OutputStreamWriter(sock.outputStream, Charsets.UTF_8)
        connectedName = peerName
        statusText = "已连接舱友：$peerName（蓝牙直连 · 不经 WiFi/流量）"
        messages.add(CabinMessage("系统", "蓝牙信道已接通：$peerName", false))
        Thread({
            val reader = BufferedReader(InputStreamReader(sock.inputStream, Charsets.UTF_8))
            try {
                while (true) {
                    val line = reader.readLine() ?: break
                    val clean = line.trim().take(160)
                    if (clean.isNotEmpty()) messages.add(CabinMessage(peerName, clean, false))
                    while (messages.size > 60) messages.removeAt(0)
                }
            } catch (_: Exception) {
                // 连接断开
            } finally {
                if (clientSocket === sock) {
                    connectedName = ""
                    statusText = "蓝牙信道已断开，可重新连接"
                    runCatching { clientSocket?.close() }
                    clientSocket = null
                    writer = null
                }
            }
        }, "zx-cabin-bt-reader").apply { isDaemon = true; start() }
    }

    fun send(text: String, myName: String): Boolean {
        val clean = text.trim().take(140)
        if (clean.isEmpty()) return false
        val w = writer
        if (w == null) { statusText = "尚未连接蓝牙舱友，先点上方已配对设备连接"; return false }
        return runCatching {
            synchronized(w) {
                w.write(clean + "\n")
                w.flush()
            }
            messages.add(CabinMessage(myName.ifBlank { "我" }, clean, true))
            while (messages.size > 60) messages.removeAt(0)
            true
        }.getOrElse {
            statusText = "发送失败，蓝牙信道已断开"
            false
        }
    }

    fun closeAll() {
        listening = false
        runCatching { clientSocket?.close() }
        runCatching { serverSocket?.close() }
        clientSocket = null
        serverSocket = null
        writer = null
        connectedName = ""
        statusText = "未连接 · 可与已配对的同伴设备直连"
    }
}
