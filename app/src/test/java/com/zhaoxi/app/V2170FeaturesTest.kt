package com.zhaoxi.app

import com.zhaoxi.app.battery.BatteryLinkProtocol
import com.zhaoxi.app.battery.BatteryMeshLayout
import com.zhaoxi.app.battery.BatteryShareEngine
import com.zhaoxi.app.clue.EmailClueHelper
import com.zhaoxi.app.media.MediaTrimmer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class V2170FeaturesTest {

    // ---------------- 邮件线索：标题与正文 ----------------

    @Test fun vagueTitleDetectionWorksForRealWorldSubjects() {
        assertTrue(EmailClueHelper.isVagueTitle("出来玩"))
        assertTrue(EmailClueHelper.isVagueTitle("Re: 出来玩"))
        assertTrue(EmailClueHelper.isVagueTitle("通知"))
        assertTrue(EmailClueHelper.isVagueTitle("在吗"))
        assertTrue(EmailClueHelper.isVagueTitle("hi"))
        assertTrue(EmailClueHelper.isVagueTitle(""))
        assertTrue(EmailClueHelper.isVagueTitle("   "))
        assertTrue(EmailClueHelper.isVagueTitle("123"))
        assertFalse(EmailClueHelper.isVagueTitle("12月30日14:00组会地点变更通知"))
        assertFalse(EmailClueHelper.isVagueTitle("答辩会议室改到弘文楼304"))
        assertFalse(EmailClueHelper.isVagueTitle("关于开展期末教学检查的安排通知"))
    }

    @Test fun mailInputHandlesGmailSenderInTitleAndHtmlBody() {
        val input = EmailClueHelper.buildMailInput(
            pkg = "com.google.android.gm",
            androidTitle = "小林 <lin@example.com>",
            subText = "出来玩",
            text = "小林",
            bigText = "<p>周六晚上七点海底捞聚餐</p><br/>地址：新街口店",
            messages = emptyList(),
            ticker = ""
        )
        assertEquals("出来玩", input.subjectTitle)
        assertTrue(input.subjectTitle != input.bodyText)
        assertTrue(input.bodyText.contains("周六晚上七点海底捞聚餐"))
        assertFalse(input.bodyText.contains("<p>"))
        assertTrue(input.titleVague)
        assertTrue(input.bodyHasTimeHint)
    }

    @Test fun emailAdStillVetoedWhilePersonalVagueInvitePasses() {
        val ad = EmailClueHelper.EmailClueInput(
            pkg = "com.tencent.androidqqmail", subjectTitle = "出来玩",
            senderHint = "商家", bodyText = "限时秒杀！明天10点优惠大促满减抢券", bodySource = "通知摘要"
        )
        assertFalse(EmailClueHelper.looksLikeEmailSchedule(ad))

        val personal = EmailClueHelper.EmailClueInput(
            pkg = "com.tencent.androidqqmail", subjectTitle = "出来玩",
            senderHint = "小林", bodyText = "周六晚上19:00新街口海底捞聚餐，不见不散", bodySource = "通知展开正文"
        )
        assertTrue(EmailClueHelper.looksLikeEmailSchedule(personal))
    }

    @Test fun localBreakdownUsesBodyWhenTitleVague() {
        val body = "小林你好！这周六（1月2日）晚上19:00我们在新街口海底捞聚餐，别迟到哈"
        val list = EmailClueHelper.localSmartBreakdown("出来玩", body, java.time.LocalDate.of(2026, 12, 29))
        assertTrue("应拆出至少一条本地结果: $list", list.isNotEmpty())
        val first = list.first()
        assertTrue("标题不应还是空泛的出来玩，实际 ${first.title}", first.title != "出来玩" && first.title.length >= 2)
        assertEquals("19:00", first.time)
    }

    @Test fun specificTitleUsedAsCoreAndBodyFillsDetails() {
        val title = "1月2日19:00实验室组会"
        val body = "地点改在理工楼201会议室，请带上实验记录本准时参加。"
        val txt = EmailClueHelper.buildSmartInputText(title, body)
        assertTrue(txt.startsWith("邮件标题：$title"))
        val list = EmailClueHelper.localSmartBreakdown(title, body, java.time.LocalDate.of(2026, 12, 29))
        assertTrue(list.isNotEmpty())
        assertEquals("19:00", list.first().time)
        assertTrue(list.first().place.isNotBlank())
    }

    // ---------------- BatteryLink 协议与拓扑 ----------------

    @Test fun batteryLinkBleFrameEncodeDecodeRoundtrip() {
        val nodeId = "BL-57CCE69BCD"
        val hash = BatteryLinkProtocol.nodeHash(nodeId)
        val adv = BatteryLinkProtocol.encodeAdv(type = 2, battery = 66, charging = true, powerSave = false, nodeHash = hash)
        assertEquals(10, adv.size)
        assertEquals(0x42.toByte(), adv[0])
        val decoded = BatteryLinkProtocol.decodeAdv(adv)
        assertNotNull(decoded)
        assertEquals(2, decoded!!.deviceType)
        assertEquals(66, decoded.batteryLevel)
        assertTrue(decoded.isCharging)
        assertFalse(decoded.powerSave)
        assertEquals(hash, decoded.nodeHash)
        // 拒绝非 'B' magic 或短帧
        assertNull(BatteryLinkProtocol.decodeAdv(byteArrayOf(0x43, 2, 1, 50, 0, 0, 0, 0, 0, 0)))
        assertNull(BatteryLinkProtocol.decodeAdv(byteArrayOf(0x42, 2)))
    }

    @Test fun batteryLinkLanAnnounceParseAndRelayFields() {
        val self = BatteryLinkProtocol.buildAnnounce(
            nodeId = "ZX-ABCDEF1234", hash = BatteryLinkProtocol.nodeHash("ZX-ABCDEF1234"),
            name = "小宋手机", model = "Pixel 8", os = "Android 16", type = 1,
            bat = 87, chg = true, ps = false, temp = 29.5f,
            peers = listOf(BatteryLinkProtocol.RelayPeer("BL-WATCH01", "手表", "Watch S1", 5, 42, false)),
            magic = BatteryLinkProtocol.LAN_MAGIC
        )
        val parsed = BatteryLinkProtocol.parseAnnounce(self.toString())
        assertNotNull(parsed)
        assertEquals("ZX-ABCDEF1234", parsed!!.id)
        assertEquals(87, parsed.bat)
        assertTrue(parsed.chg)
        assertEquals(1, parsed.peers.size)
        assertEquals(42, parsed.peers[0].bat)

        // 兼容 desktop_agent 的 chg=true、bat 整型与秒级时间戳
        val compat = JSONObject("""{"v":1,"magic":"BLNK","t":"announce","id":"Linux-AABBCC","name":"笔记本","model":"Windows","os":"Win11","type":3,"bat":55,"chg":false,"ts":1765000000}""")
        val p2 = BatteryLinkProtocol.parseAnnounce(compat.toString())
        assertNotNull(p2)
        assertEquals(55, p2!!.bat)
        assertFalse(p2.chg)
        assertEquals(1765000000000L, p2.ts)
        // bat=-1 或 magic 错误拒绝
        assertNull(BatteryLinkProtocol.parseAnnounce("""{"magic":"OTHER","t":"announce","id":"x","bat":50}"""))
        assertNull(BatteryLinkProtocol.parseAnnounce("""{"magic":"BLNK","t":"announce","id":"x","bat":-1}"""))
    }

    @Test fun batteryMeshLayoutPlacesSelfCenterAndMeshEdges() {
        fun peer(k: String, hop: Int = 0, parent: String = "") = BatteryShareEngine.PeerNode(
            key = k, nodeId = k, nodeHash = k.hashCode(), name = "设备$k", model = "M", os = "OS",
            type = 1, bat = 80, chg = false, ps = false, temp = -1f, transports = listOf("Wi-Fi"),
            lastSeen = System.currentTimeMillis(), hop = hop, parentKey = parent, parentName = "父"
        )
        val directs = listOf(peer("a"), peer("b"), peer("c"), peer("d"))
        val relays = listOf(peer("r1", hop = 1, parent = "a"))
        val g = BatteryMeshLayout.build(1000f, 600f, "self", directs, relays)
        val selfSlot = g.selfSlot()!!
        assertEquals(500f, selfSlot.center.x, 0.01f)
        assertEquals(6, g.slots.size)
        assertTrue(g.edges.any { it.kind == "self" })
        assertTrue(g.edges.any { it.kind == "relay" })
        assertTrue("4 个直连设备应有网状互联边", g.edges.any { it.kind == "mesh" })
        // 每个节点都在画布内
        assertTrue(g.slots.all { it.center.x >= 0 && it.center.x <= 1000f && it.center.y >= 0 && it.center.y <= 600f })
        // 命中测试：点击 a 节点中心能命中 a
        val aSlot = g.slotByKey("a")!!
        assertEquals("a", g.hitTest(aSlot.center, 10f)?.key)
    }

    // ---------------- 无损剪辑：时间输入与 MP3/WAV 字节级保真 ----------------

    @Test fun durationInputParsingRules() {
        assertEquals(30000L, MediaTrimmer.parseDurationInputToMs("00:30"))
        assertEquals(620000L, MediaTrimmer.parseDurationInputToMs("1020"))
        assertEquals(90000L, MediaTrimmer.parseDurationInputToMs("130"))
        assertEquals(45000L, MediaTrimmer.parseDurationInputToMs("45"))
        assertEquals(450000L, MediaTrimmer.parseDurationInputToMs("7:30"))
        assertEquals(3605500L, MediaTrimmer.parseDurationInputToMs("1:00:05.5"))
        assertNull(MediaTrimmer.parseDurationInputToMs("9:99"))
        assertNull(MediaTrimmer.parseDurationInputToMs("-10"))
        assertNull(MediaTrimmer.parseDurationInputToMs("abc"))
        assertEquals("10:20", MediaTrimmer.formatDurationMs(620000L))
        // 快捷预设防重合（修复短视频多个预设算出同一段区间导致点击看似无响应）
        for (d in listOf(3_000L, 8_000L, 15_000L, 25_000L, 50_000L, 120_000L)) {
            val presets = MediaTrimmer.buildTrimPresets(d)
            assertEquals(5, presets.size)
            val pairs = presets.map { it.second to it.third }
            assertEquals("预设区间不得重合 d=$d: $presets", presets.size, pairs.toSet().size)
            pairs.forEach { (s, e) -> assertTrue(s >= 0L && e > s && e <= d) }
        }
        // 小镇帧时钟单位换算防回归：1_000_000_000 纳秒 = 1000 毫秒 = 1 秒（而非 1,000,000 秒）
        assertEquals(1000L, com.zhaoxi.app.town.TownMotionPace.millisFromFrameNanos(1_000_000_000L))
        assertEquals(2.0f, com.zhaoxi.app.town.TownMotionPace.secondsFromFrameNanos(2_000_000_000L), 1e-4f)
        // v2.18.0 电量 5 分钟周期与在线窗口联动（在线窗口必须 > 刷新周期）
        assertEquals(300_000L, com.zhaoxi.app.battery.BatteryLinkProtocol.REFRESH_INTERVAL_MS)
        assertTrue(com.zhaoxi.app.battery.BatteryLinkProtocol.DIRECT_ONLINE_WINDOW_MS > com.zhaoxi.app.battery.BatteryLinkProtocol.REFRESH_INTERVAL_MS)
        // 小镇热区按「隔一个气球」间距分散：圆心距拉开、出口钉死不动、id 与文案不变
        val crowded = listOf(
            com.zhaoxi.app.ui.screens.Hotspot("cafe_bar", 118f, 120f, 40f, "点单", "Menu"),
            com.zhaoxi.app.ui.screens.Hotspot("cafe_buy_in", 118f, 140f, 22f, "买咖啡", "Buy"),
            com.zhaoxi.app.ui.screens.Hotspot("cafe_table", 258f, 132f, 34f, "就餐", "Eat"),
            com.zhaoxi.app.ui.screens.Hotspot("back", 180f, 226f, 34f, "返回", "Back")
        )
        val spaced = com.zhaoxi.app.town.TownHotspotSpacing.relax(crowded, indoor = true)
        val a = spaced.first { it.id == "cafe_bar" }
        val b = spaced.first { it.id == "cafe_buy_in" }
        val distAB = kotlin.math.hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble())
        assertTrue("分散后 cafe_bar 与 cafe_buy_in 距离应显著拉开，实际 $distAB", distAB >= 26.0)
        val backAfter = spaced.first { it.id == "back" }
        assertEquals(180f, backAfter.x, 0.001f)
        assertEquals(226f, backAfter.y, 0.001f)

        // v2.18.0 本机 MCP 协议全链路：instructions 无品牌触发、自然语言入历、时间/截止解析、幂等去重
        val store = java.util.Collections.synchronizedList(mutableListOf<com.zhaoxi.app.data.TaskItem>())
        val bridge = object : com.zhaoxi.app.mcp.ZhaoxiLocalMcp.Bridge {
            override fun snapshot(): List<com.zhaoxi.app.data.TaskItem> = store.toList()
            override fun addDedup(items: List<com.zhaoxi.app.data.TaskItem>): Pair<List<com.zhaoxi.app.data.TaskItem>, List<com.zhaoxi.app.data.TaskItem>> {
                val (added, skipped) = com.zhaoxi.app.mcp.ZhaoxiLocalMcpServer.computeDedup(store, items)
                store.addAll(added)
                return added to skipped
            }
            override fun updateAll(updated: List<com.zhaoxi.app.data.TaskItem>) {
                updated.forEach { u -> val i = store.indexOfFirst { it.id == u.id }; if (i >= 0) store[i] = u }
            }
        }
        val mToday = java.time.LocalDate.of(2026, 12, 30)
        val mNow = java.time.LocalTime.of(10, 0)
        val initResp = org.json.JSONObject(com.zhaoxi.app.mcp.ZhaoxiLocalMcp.handleBody(
            """{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26"}}""", bridge, mToday, mNow
        ).second)
        val ins = initResp.getJSONObject("result").getString("instructions")
        assertTrue(ins.contains("没有提到本应用的名字"))
        val toolsResp = org.json.JSONObject(com.zhaoxi.app.mcp.ZhaoxiLocalMcp.handleBody(
            """{"jsonrpc":"2.0","id":2,"method":"tools/list"}""", bridge, mToday, mNow
        ).second)
        assertEquals(3, toolsResp.getJSONObject("result").getJSONArray("tools").length())

        val callAdd = """{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"add_schedule","arguments":{"text":"帮我记一下今天下午五点前我要交实验报告"}}}"""
        val r1 = org.json.JSONObject(com.zhaoxi.app.mcp.ZhaoxiLocalMcp.handleBody(callAdd, bridge, mToday, mNow).second)
        assertFalse(r1.getJSONObject("result").optBoolean("isError", true))
        assertEquals(1, bridge.snapshot().size)
        val tCreated = bridge.snapshot().first()
        assertEquals("2026-12-30", tCreated.date)
        assertEquals("17:00", tCreated.time)
        assertTrue(tCreated.isDeadline)
        assertFalse("标题不应残留口语前缀：${tCreated.title}", tCreated.title.contains("帮我记") || tCreated.title.contains("我要"))

        com.zhaoxi.app.mcp.ZhaoxiLocalMcp.handleBody(callAdd, bridge, mToday, mNow)
        assertEquals(1, bridge.snapshot().size)

        val call2 = """{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"add_schedule","arguments":{"text":"明天我要去医院复查"}}}"""
        com.zhaoxi.app.mcp.ZhaoxiLocalMcp.handleBody(call2, bridge, mToday, mNow)
        assertEquals(2, bridge.snapshot().size)
        assertEquals("2026-12-31", bridge.snapshot().first { it.title.contains("医院") }.date)

        assertEquals(202, com.zhaoxi.app.mcp.ZhaoxiLocalMcp.handleBody("""{"jsonrpc":"2.0","method":"notifications/initialized"}""", bridge, mToday, mNow).first)
        // 小镇浮动标签防碰撞：拥挤标签排布后任意两个标签净间距都 ≥ gapPx，最高优先级标签一定保留
        val gap = 22f
        val labelCands = (0 until 14).map { i ->
            com.zhaoxi.app.town.TownTagLayout.Candidate("L$i", 100f + (i % 3) * 6f, 200f + (i % 2) * 4f, 120f, 30f, i)
        }
        val placedLabels = com.zhaoxi.app.town.TownTagLayout.layoutLabels(labelCands, 500f, 800f, gap)
        assertTrue(placedLabels.isNotEmpty() && placedLabels.any { it.key == "L0" })
        for (i in placedLabels.indices) for (j in i + 1 until placedLabels.size) {
            val clr = com.zhaoxi.app.town.TownTagLayout.minClearance(placedLabels[i], placedLabels[j])
            assertTrue("标签净间距 ${clr} 不得小于 $gap", clr >= gap - 0.05f)
        }
    }

    @Test fun mp3LosslessFrameCutPreservesEveryBitAndHeader() {
        val dir = File(System.getProperty("java.io.tmpdir"), "zx_mp3_test_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            val src = File(dir, "song.mp3")
            // 构造 200 帧 128kbps 44.1kHz MPEG1 Layer III 音频（无 ID3），每帧 payload 写入帧号特征以便逐字节核对
            val frames = ArrayList<ByteArray>()
            var curMs = 0.0
            val frameTimes = ArrayList<Pair<Double, ByteArray>>()
            for (i in 0 until 200) {
                val padding = i % 2 // 417 / 418 交替帧长（真实 CBR 常见情况）
                val frameSize = if (padding == 1) 418 else 417
                val b = ByteArray(frameSize)
                b[0] = 0xFF.toByte(); b[1] = 0xFB.toByte()
                b[2] = (0x90 or (padding shl 1)).toByte() // bitrate idx 9=128kbps, sr idx 0=44.1k, padding
                b[3] = 0x00
                // 填充可辨识的载荷（从第 4 字节起）
                for (j in 4 until frameSize) b[j] = ((i * 7 + j) % 251).toByte()
                frames.add(b)
                val durMs = 1152.0 * 1000.0 / 44100.0
                frameTimes.add(curMs to b)
                curMs += durMs
            }
            src.writeBytes(frames.reduce { acc, b -> acc + b })

            // 剪掉 600ms ~ 1500ms 区间
            val out = File(dir, "out.mp3")
            val rep = MediaTrimmer.trimMp3(src, out, 600L, 1500L)
            assertEquals(44100, rep.sampleRateHz)
            assertEquals(2, rep.channels)
            assertTrue(rep.outputDurationMs in 850L..950L)

            // 校验输出完全由原始帧顺序拼接而成（零字节改动）
            val expectedChosen = frameTimes.filter { (t, b) ->
                t + 1152.0 * 1000.0 / 44100.0 > 600L && t < 1500L
            }.map { it.second }
            val expectedBytes = expectedChosen.reduce { acc, b -> acc + b }
            val actualBytes = out.readBytes()
            assertTrue("MP3 帧数或字节与原帧完全一致", expectedBytes.contentEquals(actualBytes))
            assertEquals(rep.method.contains("MP3"), true)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun wavLosslessPcmCutPreservesSampleRateAndExactSamples() {
        val dir = File(System.getProperty("java.io.tmpdir"), "zx_wav_test_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            val sr = 8000
            val totalSamples = 8000 // 1 秒 16-bit 单声道 PCM（16000 字节）
            val pcm = ByteArray(totalSamples * 2)
            for (i in 0 until totalSamples) {
                val sample = (kotlin.math.sin(2 * Math.PI * i / 50.0) * 20000).toInt()
                pcm[i * 2] = (sample and 0xFF).toByte()
                pcm[i * 2 + 1] = ((sample shr 8) and 0xFF).toByte()
            }
            val src = File(dir, "voice.wav")
            val bb = ByteBuffer.allocate(44 + pcm.size).order(ByteOrder.LITTLE_ENDIAN)
            bb.put("RIFF".toByteArray(Charsets.US_ASCII)); bb.putInt(36 + pcm.size)
            bb.put("WAVE".toByteArray(Charsets.US_ASCII)); bb.put("fmt ".toByteArray(Charsets.US_ASCII))
            bb.putInt(16); bb.putShort(1.toShort()); bb.putShort(1.toShort()) // PCM mono
            bb.putInt(sr); bb.putInt(sr * 2); bb.putShort(2.toShort()); bb.putShort(16.toShort())
            bb.put("data".toByteArray(Charsets.US_ASCII)); bb.putInt(pcm.size)
            bb.put(pcm)
            src.writeBytes(bb.array())

            val out = File(dir, "voice_cut.wav")
            val rep = MediaTrimmer.trimWav(src, out, 120L, 460L)
            assertEquals(8000, rep.sampleRateHz)
            assertEquals(1, rep.channels)
            assertEquals(128, rep.bitrateKbps)
            val outBytes = out.readBytes()
            assertEquals(44 + (outBytes.size - 44), outBytes.size)
            // 起点 120ms = 1920 字节（blockAlign=2 对齐），终点 460ms = 7360 字节
            val expectedPcm = pcm.copyOfRange(1920, 7360)
            assertTrue("PCM 样本字节必须逐字节一致", expectedPcm.contentEquals(outBytes.copyOfRange(44, outBytes.size)))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun vagueTitleLocalBreakdownProducesCleanTwoActivitiesWithoutGreetingNoise() {
        val body = "小林你好！这周六（1月2日）晚上19:00我们在新街口海底捞聚餐，吃完去万达影城看20:40那场的《星河漫游》，座位2号厅5排8座，别迟到哈～"
        val list = EmailClueHelper.localSmartBreakdown("出来玩", body, java.time.LocalDate.of(2026, 12, 29))
        println("clean local items=" + list.map { "${it.title}|${it.date}|${it.time}|${it.place}|${it.type.label}" })
        assertEquals("应拆出聚餐与看电影两条，不拆问候和座位尾注，实际 $list", 2, list.size)
        val meal = list.firstOrNull { it.time == "19:00" }
        val movie = list.firstOrNull { it.time == "20:40" }
        assertTrue("19:00 聚餐项缺失: $list", meal != null)
        assertTrue("20:40 电影项缺失: $list", movie != null)
        assertTrue(meal!!.title.contains("聚餐") && !meal.title.contains("小林") && !meal.title.startsWith("们"))
        assertTrue("电影标题应含作品名: ${movie!!.title}", movie.title.contains("星河漫游"))
        assertTrue("地点不应带吃完去前缀: ${movie.place}", movie.place.contains("万达影城") && !movie.place.contains("吃完") && !movie.place.startsWith("去"))
        assertEquals("2027-01-02", meal.date)
        assertFalse("地点残留主语前缀: ${meal.place}", meal.place.startsWith("们") || meal.place.startsWith("在") || meal.place.contains("我们"))
    }
}
