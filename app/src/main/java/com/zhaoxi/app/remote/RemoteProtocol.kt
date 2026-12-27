package com.zhaoxi.app.remote

/**
 * 朝夕手机远控 · 协议与小工具（纯函数，便于单测）。
 *
 * 两台安装了朝夕的手机在同一 Wi-Fi / 热点下：
 * - 被控端：前台服务开 TCP 端口 + UDP 发现应答（47811），并展示 4 位配对码；
 * - 控制端：广播发现设备 → 输入配对码握手 → 之后逐行发送指令（翻页 / 移动光标 / 点击 / 滚动 / 缩放…）。
 * 蓝牙（已在系统里配对的设备）走同一套握手与指令，只是换一条字节流。
 * 所有消息都是 UTF-8 单行文本，字段用 '|' 或空格分隔。
 *
 * v2.7.7 起每条指令都有结果回执：
 *   OK / OK PONG
 *   ERR PIN · ERR CMD · ERR NO_ACCESSIBILITY · ERR LOCKED · ERR CANCELLED · ERR TIMEOUT · ERR GESTURE
 * 控制端逐条读回执，把失败原因（锁屏、无障碍被关、手势被取消）直接显示出来，不再静默失败。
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
    const val CMD_LONG = "long"          // 在光标处长按（定长 680ms 的按住再松开）
    const val CMD_PRESS = "press"        // 触控板长按 = 按住鼠标左键不放（之后可接 drag / drop）
    const val CMD_DRAG = "drag"          // 按住并移动：drag <x> <y>（光标跟着走，被按住的内容一起拖）
    const val CMD_DROP = "drop"          // 松开鼠标左键（结束 press / drag）
    const val CMD_RIGHT = "right"        // 在光标处右键（触控板双指轻点 / 右下角轻点）
    const val CMD_SCROLL = "scroll"      // 双指滚动：scroll <dx> <dy>（屏幕比例位移，方向 = 双指在触控板上的移动方向）
    const val CMD_ZOOM = "zoom"          // 双指捏合缩放：zoom in / zoom out
    const val CMD_BACK = "back"          // 系统返回
    const val CMD_HOME = "home"          // 回到桌面
    const val CMD_RECENTS = "recents"    // 最近任务
    const val CMD_NOTIF = "notif"        // 下拉通知栏
    const val CMD_PING = "ping"
    // v2.8.0 双向文件互传：对端开始发文件前的通知（name_b64 mime_b64 size）
    const val CMD_FNOTIFY = "fnotify"

    // 回执里的错误码
    const val ERR_LOCKED = "LOCKED"
    const val ERR_NO_ACCESSIBILITY = "NO_ACCESSIBILITY"
    const val ERR_CANCELLED = "CANCELLED"
    const val ERR_TIMEOUT = "TIMEOUT"
    const val ERR_GESTURE = "GESTURE"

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

    /** 握手：HELLO <4 位配对码> <控制端名称，空格换成下划线> [文件服务端口] */
    fun hello(pin: String, controllerName: String, filePort: Int = 0): String =
        "HELLO ${pin4(pin)} " + controllerName.trim().replace(' ', '_').ifBlank { "Controller" } +
            if (filePort in 1..65535) " $filePort" else ""

    /** 文件通知：fnotify <name_b64> <mime_b64> <size> */
    fun fnotifyCmd(name: String, mime: String, size: Long): String =
        "$CMD_FNOTIFY ${RemoteFileProtocol.encodeB64(RemoteFileProtocol.safeName(name))} " +
            RemoteFileProtocol.encodeB64(mime) + " $size"

    fun parseFnotify(args: List<String>): Triple<String, String, Long>? {
        if (args.size < 3) return null
        val size = args[2].toLongOrNull() ?: return null
        if (size <= 0L || size > RemoteFileProtocol.MAX_FILE_SIZE) return null
        val name = runCatching { RemoteFileProtocol.safeName(RemoteFileProtocol.decodeB64(args[0])) }.getOrNull() ?: return null
        val mime = runCatching { RemoteFileProtocol.decodeB64(args[1]).take(120) }.getOrDefault("application/octet-stream")
        return Triple(name, mime, size)
    }

    fun moveCmd(x: Float, y: Float): String = "move %.3f %.3f".format(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))

    fun dragCmd(x: Float, y: Float): String = "drag %.3f %.3f".format(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))

    fun scrollCmd(dx: Float, dy: Float): String =
        "scroll %.3f %.3f".format(dx.coerceIn(-0.30f, 0.30f), dy.coerceIn(-0.30f, 0.30f))

    fun zoomCmd(inward: Boolean): String = CMD_ZOOM + if (inward) " in" else " out"

    /** 触控板拖动增量（按板宽高归一化）→ 新的光标位置（0..1）。灵敏度 1 时划过整块板正好走完一屏。 */
    fun moveCursor(curX: Float, curY: Float, dxNorm: Float, dyNorm: Float, sensitivity: Float = 1.0f): Pair<Float, Float> {
        val nx = (curX + dxNorm * sensitivity).coerceIn(0f, 1f)
        val ny = (curY + dyNorm * sensitivity).coerceIn(0f, 1f)
        return nx to ny
    }

    /**
     * 被控端把 scroll 的归一化位移换算成一次滑动的向量：
     * 方向不变，长度钳到 0.06..0.30（屏宽/屏高的比例）；过小或非法返回 null（不滑）。
     */
    fun scrollVector(dx: Float, dy: Float): Pair<Float, Float>? {
        if (dx.isNaN() || dy.isNaN()) return null
        val len = kotlin.math.sqrt(dx * dx + dy * dy)
        if (len < 0.004f) return null
        val target = len.coerceIn(0.06f, 0.30f)
        val k = target / len
        return dx * k to dy * k
    }

    /**
     * 三指手势判定（位移为归一化后的屏幕比例）：
     * 位移不到阈值 → 轻点 = 最近任务；左右滑 = 返回 / 通知栏；上下滑 = 最近任务 / 桌面。
     */
    fun threeFingerAction(dx: Float, dy: Float, threshold: Float = 0.07f): String {
        val dist = kotlin.math.sqrt(dx * dx + dy * dy)
        if (dist < threshold) return CMD_RECENTS
        return if (kotlin.math.abs(dx) >= kotlin.math.abs(dy)) {
            if (dx < 0f) CMD_BACK else CMD_NOTIF
        } else {
            if (dy < 0f) CMD_RECENTS else CMD_HOME
        }
    }

    data class Reply(
        val ok: Boolean, val peerName: String = "", val accessibility: Boolean = false,
        val error: String = "", val filePort: Int = 0, val rom: String = ""
    )

    /** 解析握手应答：OK|<型号>|<无障碍是否开启 1/0> [<文件服务端口>|<系统>] 或 ERR <原因>。 */
    fun parseHelloReply(line: String): Reply {
        val p = line.trim().split("|")
        return when (p.getOrNull(0)?.trim()) {
            "OK" -> Reply(
                true,
                p.getOrNull(1)?.trim()?.ifBlank { null } ?: "朝夕设备",
                p.getOrNull(2)?.trim() == "1",
                filePort = p.getOrNull(3)?.trim()?.toIntOrNull()?.takeIf { it in 1..65535 } ?: 0,
                rom = p.getOrNull(4)?.trim().orEmpty()
            )
            "ERR" -> Reply(false, error = p.getOrNull(1)?.trim().orEmpty())
            else -> Reply(false, error = "BAD_REPLY")
        }
    }

    /** 指令回执：以 "ERR " 开头时返回错误码，其余返回空串（OK / OK PONG）。 */
    fun errCode(ack: String): String {
        val t = ack.trim()
        if (!t.startsWith("ERR")) return ""
        return t.removePrefix("ERR").trim().split(" ").firstOrNull().orEmpty()
    }

    /** 解析一条指令：返回 op 与参数；不认识的指令返回 null。 */
    fun parseCommand(line: String): Pair<String, List<String>>? {
        val t = line.trim()
        if (t.isEmpty()) return null
        val parts = t.split(Regex("\\s+"))
        val op = parts[0].lowercase()
        val args = parts.drop(1)
        return when (op) {
            CMD_NEXT, CMD_PREV, CMD_CLICK, CMD_DOUBLE, CMD_LONG, CMD_RIGHT, CMD_PRESS, CMD_DROP, CMD_BACK, CMD_HOME, CMD_RECENTS, CMD_NOTIF, CMD_PING ->
                op to args
            "move", CMD_DRAG ->
                if (args.size >= 2 && args[0].toFloatOrNull() != null && args[1].toFloatOrNull() != null) op to args else null
            CMD_SCROLL -> if (args.size >= 2 && args[0].toFloatOrNull() != null && args[1].toFloatOrNull() != null) op to args else null
            CMD_ZOOM -> if (args.size >= 1 && (args[0].equals("in", true) || args[0].equals("out", true))) op to args else null
            CMD_FNOTIFY -> if (args.size >= 3 && parseFnotify(args) != null) op to args else null
            else -> null
        }
    }
}
