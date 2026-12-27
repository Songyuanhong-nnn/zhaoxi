package com.zhaoxi.app.remote

/**
 * 朝夕手机远控 · 协议与小工具（纯函数，便于单测）。
 *
 * 两台安装了朝夕的手机在同一 Wi-Fi / 热点下：
 * - 被控端：前台服务开 TCP 端口 + UDP 发现应答（47811），并展示 4 位配对码；
 * - 控制端：广播发现设备 → 输入配对码握手 → 之后逐行发送指令（翻页 / 移动光标 / 点击 / 返回…）。
 * 蓝牙（已在系统里配对的设备）走同一套握手与指令，只是换一条字节流。
 * 所有消息都是 UTF-8 单行文本，字段用 '|' 或空格分隔。
 */
object RemoteProtocol {
    const val TCP_PORT = 47810
    const val DISCOVERY_PORT = 47811
    const val DISCOVERY_REQ = "ZHAOXI_RC_DISCOVER_V1"
    const val DISCOVERY_PREFIX = "ZHAOXI_RC_HERE|"
    const val BT_UUID = "7d2b5a1e-6f3c-4c88-9e3d-2b9a6b0e8c41"
    const val BT_SERVICE_NAME = "ZhaoxiRemote"

    // 指令 op
    const val CMD_NEXT = "next"          // 下一页（向上滑：PPT / 文档下一页，抖音下一个）
    const val CMD_PREV = "prev"          // 上一页（向下滑）
    const val CMD_CLICK = "click"        // 在光标处单击
    const val CMD_DOUBLE = "dblclick"    // 在光标处双击
    const val CMD_LONG = "long"          // 在光标处长按
    const val CMD_BACK = "back"          // 系统返回
    const val CMD_HOME = "home"          // 回到桌面
    const val CMD_RECENTS = "recents"    // 最近任务
    const val CMD_PING = "ping"

    data class Discovered(val host: String, val port: Int, val name: String)

    /** 只保留数字并截到 4 位。 */
    fun pin4(raw: String): String = raw.filter { it.isDigit() }.take(4)

    fun randomPin(): String = (1000..9999).random().toString()

    /** 被控端回复 UDP 发现请求：ZHAOXI_RC_HERE|<型号>|<tcpPort> */
    fun discoveryReply(model: String, tcpPort: Int): String =
        DISCOVERY_PREFIX + model.replace('|', ' ').replace('\n', ' ').trim().take(24) + "|" + tcpPort

    fun parseDiscoveryReply(line: String, host: String): Discovered? {
        if (!line.startsWith(DISCOVERY_PREFIX)) return null
        val parts = line.trim().split("|")
        if (parts.size < 3) return null
        val port = parts[2].trim().toIntOrNull() ?: return null
        if (port !in 1..65535) return null
        return Discovered(host, port, parts[1].trim().ifBlank { "朝夕设备" })
    }

    /** 握手：HELLO <4 位配对码> <控制端名称，空格换成下划线> */
    fun hello(pin: String, controllerName: String): String =
        "HELLO ${pin4(pin)} " + controllerName.trim().replace(' ', '_').ifBlank { "Controller" }

    fun moveCmd(x: Float, y: Float): String = "move %.3f %.3f".format(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))

    /** 触控板拖动增量（按板宽高归一化）→ 新的光标位置（0..1）。灵敏度 1 时划过整块板正好走完一屏。 */
    fun moveCursor(curX: Float, curY: Float, dxNorm: Float, dyNorm: Float, sensitivity: Float = 1.0f): Pair<Float, Float> {
        val nx = (curX + dxNorm * sensitivity).coerceIn(0f, 1f)
        val ny = (curY + dyNorm * sensitivity).coerceIn(0f, 1f)
        return nx to ny
    }

    data class Reply(val ok: Boolean, val peerName: String = "", val accessibility: Boolean = false, val error: String = "")

    /** 解析握手应答：OK|<型号>|<无障碍是否开启 1/0> 或 ERR <原因>。 */
    fun parseHelloReply(line: String): Reply {
        val p = line.trim().split("|")
        return when (p.getOrNull(0)?.trim()) {
            "OK" -> Reply(true, p.getOrNull(1)?.trim()?.ifBlank { null } ?: "朝夕设备", p.getOrNull(2)?.trim() == "1")
            "ERR" -> Reply(false, error = p.getOrNull(1)?.trim().orEmpty())
            else -> Reply(false, error = "BAD_REPLY")
        }
    }

    /** 解析一条指令：返回 op 与参数；不认识的指令返回 null。 */
    fun parseCommand(line: String): Pair<String, List<String>>? {
        val t = line.trim()
        if (t.isEmpty()) return null
        val parts = t.split(Regex("\\s+"))
        val op = parts[0].lowercase()
        val args = parts.drop(1)
        return when (op) {
            CMD_NEXT, CMD_PREV, CMD_CLICK, CMD_DOUBLE, CMD_LONG, CMD_BACK, CMD_HOME, CMD_RECENTS, CMD_PING -> op to args
            "move" -> if (args.size >= 2 && args[0].toFloatOrNull() != null && args[1].toFloatOrNull() != null) op to args else null
            else -> null
        }
    }
}
