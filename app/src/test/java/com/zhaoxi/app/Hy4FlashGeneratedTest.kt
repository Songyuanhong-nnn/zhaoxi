package com.zhaoxi.app

import com.zhaoxi.app.battery.BatteryLinkProtocol
import com.zhaoxi.app.clue.EmailClueHelper
import com.zhaoxi.app.media.MediaTrimmer
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.time.LocalDate
import java.util.zip.CRC32

class Hy4FlashGeneratedTest {

    @Test
    fun vagueTitleNullEmptyAndPurePunctuation() {
        assertTrue(EmailClueHelper.isVagueTitle(null))
        assertTrue(EmailClueHelper.isVagueTitle(""))
        assertTrue(EmailClueHelper.isVagueTitle("   \t\n  "))
        assertTrue(EmailClueHelper.isVagueTitle("！！！？？？"))
        assertTrue(EmailClueHelper.isVagueTitle("...."))
        assertTrue(EmailClueHelper.isVagueTitle("【】（）<>~…·•"))
    }

    @Test
    fun vagueTitlePrefixesAndFullWidthColon() {
        assertTrue(EmailClueHelper.isVagueTitle("Re:出来玩"))
        assertTrue(EmailClueHelper.isVagueTitle("FWD：重要通知"))
        assertTrue(EmailClueHelper.isVagueTitle("回复： 转发: 通知"))
        assertTrue(EmailClueHelper.isVagueTitle("Re:Fwd:123"))
        assertTrue(EmailClueHelper.isVagueTitle("答复：请查收"))
        assertFalse(EmailClueHelper.isVagueTitle("Re: 明天14:00答辩"))
        assertFalse(EmailClueHelper.isVagueTitle("Fwd：12月30日14:00答辩会议室改到弘文楼304"))
    }

    @Test
    fun vagueTitleEmojiNoiseBugExposure() {
        assertTrue("Emoji-only title should be vague", EmailClueHelper.isVagueTitle("👋 👋 👋"))
        assertTrue("Emoji plus hi should be vague", EmailClueHelper.isVagueTitle("🎉 hi 😊"))
    }

    @Test
    fun vagueTitleShortDigitsAndSpecificSchedule() {
        assertTrue(EmailClueHelper.isVagueTitle("玩"))
        assertTrue(EmailClueHelper.isVagueTitle("开会"))
        assertTrue(EmailClueHelper.isVagueTitle("hi"))
        assertTrue(EmailClueHelper.isVagueTitle("测试"))
        assertTrue(EmailClueHelper.isVagueTitle("1234"))
        assertTrue(EmailClueHelper.isVagueTitle("玩一下"))
        assertFalse(EmailClueHelper.isVagueTitle("明天答辩"))
        assertFalse(EmailClueHelper.isVagueTitle("提交论文"))
        assertFalse(EmailClueHelper.isVagueTitle("12月30日14:00答辩会议室改到弘文楼304"))
    }

    @Test
    fun mailPackageDetection() {
        assertTrue(EmailClueHelper.isMailPackage("com.tencent.androidqqmail"))
        assertTrue(EmailClueHelper.isMailPackage("COM.GOOGLE.ANDROID.GM"))
        assertTrue(EmailClueHelper.isMailPackage("com.foo.mailclient"))
        assertFalse(EmailClueHelper.isMailPackage("com.zhaoxi.app"))
        assertFalse(EmailClueHelper.isMailPackage("com.tencent.mm"))
    }

    @Test
    fun timeHintDetection() {
        assertTrue(EmailClueHelper.hasTimeOrDateHint("明天下午3点"))
        assertTrue(EmailClueHelper.hasTimeOrDateHint("12月30日"))
        assertTrue(EmailClueHelper.hasTimeOrDateHint("20:30"))
        assertTrue(EmailClueHelper.hasTimeOrDateHint("2025/01/02"))
        assertTrue(EmailClueHelper.hasTimeOrDateHint("下周"))
        assertTrue(EmailClueHelper.hasTimeOrDateHint("Jan 5"))
        assertFalse(EmailClueHelper.hasTimeOrDateHint("十点集合"))
        assertFalse(EmailClueHelper.hasTimeOrDateHint(""))
    }

    @Test
    fun stripHtmlEntitiesAndLineBreaks() {
        val raw = "<div>明天&nbsp;10:00 &amp; &quot;A楼&quot; &#39;集合&#39;</div><br/>请看&lt;通知&gt;"
        assertEquals(
            "明天 10:00 & \"A楼\" '集合'\n请看<通知>",
            EmailClueHelper.stripHtmlToPlain(raw)
        )
    }

    @Test
    fun stripHtmlQuotedPrintableAndPlainNewlines() {
        assertEquals("第一行\n第二行", EmailClueHelper.stripHtmlToPlain("第一行\r\n\r\n第二行"))
        assertEquals("上午10点集合", EmailClueHelper.stripHtmlToPlain("上午10点=\r\n集合"))
    }

    @Test
    fun buildMailInputSwapsSenderAndSubject() {
        val input = EmailClueHelper.buildMailInput(
            pkg = "com.google.android.gm",
            androidTitle = "张三",
            subText = "明天10:00开会",
            text = "",
            bigText = "",
            messages = emptyList(),
            ticker = "新邮件"
        )
        assertTrue(input.combined.startsWith("邮件标题：明天10:00开会"))
        assertFalse(input.titleVague)
        assertFalse(input.bodyHasTimeHint)
    }

    @Test
    fun buildMailInputUsesMessagesAndStripsHtml() {
        val input = EmailClueHelper.buildMailInput(
            pkg = "com.tencent.androidqqmail",
            androidTitle = "通知",
            subText = "",
            text = "",
            bigText = "<p>明天&nbsp;10:00 在A楼</p>",
            messages = listOf("请带材料", "  ", "<b>地点：A楼</b>")
        )
        assertTrue(input.titleVague)
        assertTrue(input.bodyHasTimeHint)
        assertTrue(input.combined.startsWith("邮件标题：通知"))
        assertTrue(input.combined.contains("明天 10:00 在A楼"))
        assertTrue(input.combined.contains("请带材料"))
        assertTrue(input.combined.contains("地点：A楼"))
        assertFalse(input.combined.contains("<b>"))
    }

    @Test
    fun looksLikeEmailScheduleBlocksAds() {
        val ad = EmailClueHelper.EmailClueInput(
            pkg = "com.tencent.androidqqmail",
            subjectTitle = "限时折扣通知",
            senderHint = "促销部",
            bodyText = "明天10:00 会议室集合",
            bodySource = "通知展开正文"
        )
        assertFalse(EmailClueHelper.looksLikeEmailSchedule(ad))

        val coupon = EmailClueHelper.EmailClueInput(
            pkg = "com.netease.mobimail",
            subjectTitle = "邀请",
            senderHint = "商城",
            bodyText = "周六下午领券红包，来店领取",
            bodySource = "通知展开正文"
        )
        assertFalse(EmailClueHelper.looksLikeEmailSchedule(coupon))
    }

    @Test
    fun looksLikeEmailScheduleAcceptsPrivateInvites() {
        val invite1 = EmailClueHelper.EmailClueInput(
            pkg = "com.tencent.androidqqmail",
            subjectTitle = "出来玩",
            senderHint = "小王",
            bodyText = "明天下午3点去新街口海底捞",
            bodySource = "通知展开正文"
        )
        assertTrue(EmailClueHelper.looksLikeEmailSchedule(invite1))

        val invite2 = EmailClueHelper.EmailClueInput(
            pkg = "com.google.android.gm",
            subjectTitle = "在吗",
            senderHint = "小李",
            bodyText = "周六晚上一起吃饭，地点新街口",
            bodySource = "通知展开正文"
        )
        assertTrue(EmailClueHelper.looksLikeEmailSchedule(invite2))
    }

    @Test
    fun buildSmartInputTextDistinguishesVagueAndSpecific() {
        val vague = EmailClueHelper.buildSmartInputText("通知", "明天14:00组会")
        assertTrue(vague.startsWith("这是一封标题空泛的邮件，原标题为「通知」"))
        assertTrue(vague.contains("明天14:00组会"))

        val specific = EmailClueHelper.buildSmartInputText("12月30日14:00答辩", "地点弘文楼304")
        assertTrue(specific.startsWith("邮件标题：12月30日14:00答辩"))
        assertTrue(specific.contains("邮件正文（供补充地点、具体时刻与备注细节）"))
        assertTrue(specific.contains("地点弘文楼304"))
    }

    @Test
    fun localSmartBreakdownEmptyReturnsEmpty() {
        val today = LocalDate.of(2025, 1, 1)
        assertTrue(EmailClueHelper.localSmartBreakdown("", "", today).isEmpty())
    }

    @Test
    fun extractPlaceHintFromLabeledText() {
        assertEquals("弘文楼304会议室", EmailClueHelper.extractPlaceHint("地点改在弘文楼304会议室，明天见"))
        assertEquals("新街口海底捞", EmailClueHelper.extractPlaceHint("地址：新街口海底捞"))
        assertEquals("", EmailClueHelper.extractPlaceHint("  "))
    }

    @Test
    fun durationParsingBoundariesAndFallbacks() {
        assertEquals(620000L, MediaTrimmer.parseDurationInputToMs("10:20"))
        assertEquals(620000L, MediaTrimmer.parseDurationInputToMs("1020"))
        assertEquals(90000L, MediaTrimmer.parseDurationInputToMs("130"))
        assertEquals(45000L, MediaTrimmer.parseDurationInputToMs("45"))
        assertEquals(160000L, MediaTrimmer.parseDurationInputToMs("160"))
        assertEquals(199000L, MediaTrimmer.parseDurationInputToMs("199"))
        assertEquals(1699000L, MediaTrimmer.parseDurationInputToMs("1699"))
        assertEquals(1250L, MediaTrimmer.parseDurationInputToMs("1.25"))
        assertEquals(620500L, MediaTrimmer.parseDurationInputToMs("10:20.500"))
        assertEquals(3723000L, MediaTrimmer.parseDurationInputToMs("01:02:03"))

        assertNull(MediaTrimmer.parseDurationInputToMs(""))
        assertNull(MediaTrimmer.parseDurationInputToMs("-10"))
        assertNull(MediaTrimmer.parseDurationInputToMs("abc"))
        assertNull(MediaTrimmer.parseDurationInputToMs("00:60"))
        assertNull(MediaTrimmer.parseDurationInputToMs("1:02:60"))
    }

    @Test
    fun durationFormattingAndValidationErrors() {
        assertEquals("10:20", MediaTrimmer.formatDurationMs(620000L))
        assertEquals("1:01:01.000", MediaTrimmer.formatDurationMs(3661000L, true))
        assertEquals("00:00", MediaTrimmer.formatDurationMs(-5L))

        MediaTrimmer.validateRange(1000L, 1500L, 5000L)
        assertTrimException("开始时间不能小于 0") { MediaTrimmer.validateRange(-1L, 1000L) }
        assertTrimException("结束时间必须大于开始时间") { MediaTrimmer.validateRange(1000L, 1000L) }
        assertTrimException("裁剪片段太短") { MediaTrimmer.validateRange(1000L, 1199L) }
        assertTrimException("开始时间已超出原文件总时长") { MediaTrimmer.validateRange(5000L, 6000L, 4000L) }
    }

    @Test
    fun trimMp3ByteExactCutWithPaddingFrames() {
        val dir = createTempDir("mp3")
        try {
            val input = File(dir, "source.mp3")
            val output = File(dir, "clip.mp3")
            val (frames, inputBytes) = makeMp3Frames(100, padEveryOther = true)
            writeAll(input, inputBytes)

            val startMs = 500L
            val endMs = 1500L
            val report = MediaTrimmer.trimMp3(input, output, startMs, endMs)

            val frameDur = 1152.0 * 1000.0 / 44100.0
            val chosen = frames.filter { it.startMs + frameDur > startMs.toDouble() && it.startMs < endMs.toDouble() }
            assertTrue(chosen.isNotEmpty())

            val expectedStart = java.lang.Math.round(chosen.first().startMs)
            val expectedEnd = java.lang.Math.round(chosen.last().startMs + frameDur)
            val expectedBytes = ByteArrayOutputStream()
            for (f in chosen) {
                expectedBytes.write(inputBytes, f.pos.toInt(), f.size)
            }

            assertEquals("MP3 帧级直拷（零重编码）", report.method)
            assertEquals(expectedStart, report.actualStartMs)
            assertEquals(expectedEnd, report.actualEndMs)
            assertEquals(expectedEnd - expectedStart, report.outputDurationMs)
            assertEquals(44100, report.sampleRateHz)
            assertEquals(2, report.channels)
            assertTrue("bitrateKbps=${report.bitrateKbps}", report.bitrateKbps in 120..140)
            assertEquals(expectedBytes.size().toLong(), report.outputBytes)
            assertArrayEquals(expectedBytes.toByteArray(), readAll(output))
        } finally {
            deleteDir(dir)
        }
    }

    @Test
    fun trimWavByteExactCut() {
        val dir = createTempDir("wav")
        try {
            val input = File(dir, "source.wav")
            val output = File(dir, "clip.wav")
            val wavBytes = writeFakeWav(input, durationMs = 3000)

            val report = MediaTrimmer.trimWav(input, output, 1000L, 2000L)

            val frameBytes = 4
            val startFrame = 44100
            val endFrame = 88200
            val pcmStart = 44 + startFrame * frameBytes
            val pcmEnd = 44 + endFrame * frameBytes
            val expectedPcm = wavBytes.copyOfRange(pcmStart, pcmEnd)
            val outBytes = readAll(output)

            assertEquals(1000L, report.actualStartMs)
            assertEquals(2000L, report.actualEndMs)
            assertEquals(1000L, report.outputDurationMs)
            assertEquals(44100, report.sampleRateHz)
            assertEquals(2, report.channels)
            assertTrue("bitrateKbps=${report.bitrateKbps}", report.bitrateKbps in 1400..1420)
            assertEquals(44 + expectedPcm.size, outBytes.size)
            assertEquals(expectedPcm.size.toLong(), report.outputBytes - 44L)
            assertEquals(36 + expectedPcm.size, getLe32(outBytes, 4))
            assertEquals(44100, getLe32(outBytes, 24))
            assertEquals(2, getLe16(outBytes, 22))
            assertEquals(expectedPcm.size, getLe32(outBytes, 40))
            assertArrayEquals(expectedPcm, outBytes.copyOfRange(44, outBytes.size))
        } finally {
            deleteDir(dir)
        }
    }

    @Test
    fun trimWavAndMp3InvalidFilesThrow() {
        val dir = createTempDir("invalid")
        try {
            val invalidWav = File(dir, "bad.wav")
            writeAll(invalidWav, ByteArray(64))
            assertTrimException("不是有效的 WAV") {
                MediaTrimmer.trimWav(invalidWav, File(dir, "wav-out.wav"), 100L, 500L)
            }

            val invalidMp3 = File(dir, "bad.mp3")
            writeAll(invalidMp3, ByteArray(64))
            assertTrimException("未在文件中找到有效 MP3 音频帧") {
                MediaTrimmer.trimMp3(invalidMp3, File(dir, "mp3-out.mp3"), 100L, 500L)
            }
        } finally {
            deleteDir(dir)
        }
    }

    @Test
    fun advEncodeDecodeExtremesAndNegativeHash() {
        assertEquals(0xFFFF, BatteryLinkProtocol.ADV_COMPANY_ID)
        assertEquals(9876, BatteryLinkProtocol.LAN_DISCOVERY_PORT)

        val lowFrame = BatteryLinkProtocol.encodeAdv(1, 0, false, false, 0)
        assertArrayEquals(
            byteArrayOf(0x42, 0x02, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00),
            lowFrame
        )
        val low = BatteryLinkProtocol.decodeAdv(lowFrame)!!
        assertEquals(2, low.version)
        assertEquals(1, low.deviceType)
        assertEquals(0, low.batteryLevel)
        assertFalse(low.isCharging)
        assertFalse(low.powerSave)
        assertEquals(0, low.nodeHash)

        var negativeHash = 0
        for (i in 0..2048) {
            val h = BatteryLinkProtocol.nodeHash("hy4-neg-$i")
            if (h < 0) {
                negativeHash = h
                break
            }
        }
        assertTrue("Expected a negative CRC32 int hash", negativeHash < 0)

        val highFrame = BatteryLinkProtocol.encodeAdv(5, 100, true, true, negativeHash)
        val high = BatteryLinkProtocol.decodeAdv(highFrame)!!
        assertEquals(5, high.deviceType)
        assertEquals(100, high.batteryLevel)
        assertTrue(high.isCharging)
        assertTrue(high.powerSave)
        assertEquals(negativeHash, high.nodeHash)
    }

    @Test
    fun advDecodeInvalidAndClamps() {
        assertNull(BatteryLinkProtocol.decodeAdv(null))
        assertNull(BatteryLinkProtocol.decodeAdv(byteArrayOf(0x42, 0x02, 0x01, 0x50)))
        assertNull(BatteryLinkProtocol.decodeAdv(byteArrayOf(0x41, 0x02, 0x01, 0x50, 0, 0, 0, 0, 0, 0)))

        val clampedHigh = BatteryLinkProtocol.decodeAdv(
            BatteryLinkProtocol.encodeAdv(99, 150, true, false, Int.MIN_VALUE)
        )!!
        assertEquals(6, clampedHigh.deviceType)
        assertEquals(100, clampedHigh.batteryLevel)
        assertTrue(clampedHigh.isCharging)
        assertFalse(clampedHigh.powerSave)
        assertEquals(Int.MIN_VALUE, clampedHigh.nodeHash)

        val clampedLow = BatteryLinkProtocol.decodeAdv(
            BatteryLinkProtocol.encodeAdv(0, -5, false, true, Int.MAX_VALUE)
        )!!
        assertEquals(1, clampedLow.deviceType)
        assertEquals(0, clampedLow.batteryLevel)
        assertFalse(clampedLow.isCharging)
        assertTrue(clampedLow.powerSave)
        assertEquals(Int.MAX_VALUE, clampedLow.nodeHash)
    }

    @Test
    fun nodeHashMatchesCrc32AndConstants() {
        assertEquals("BLNK", BatteryLinkProtocol.LAN_MAGIC)
        assertEquals("ZXBAT", BatteryLinkProtocol.ZX_MAGIC)

        val id = "node-αβγ-001"
        val crc = CRC32()
        crc.update(id.toByteArray(Charsets.UTF_8))
        assertEquals(crc.value.toInt(), BatteryLinkProtocol.nodeHash(id))
        assertEquals(BatteryLinkProtocol.nodeHash(id), BatteryLinkProtocol.nodeHash(id))
    }

    @Test
    fun parseAnnounceMissingFieldsAndInvalidMagicOrType() {
        assertNull(BatteryLinkProtocol.parseAnnounce("{"))
        assertNull(BatteryLinkProtocol.parseAnnounce("""{"magic":"ABCD","t":"announce","id":"n1","bat":80}"""))
        assertNull(BatteryLinkProtocol.parseAnnounce("""{"t":"announce","id":"n1","bat":80}"""))
        assertNull(BatteryLinkProtocol.parseAnnounce("""{"magic":"BLNK","t":"query","id":"n1","bat":80}"""))
        assertNull(BatteryLinkProtocol.parseAnnounce("""{"magic":"BLNK","t":"announce","bat":80}"""))
        assertNull(BatteryLinkProtocol.parseAnnounce("""{"magic":"BLNK","t":"announce","id":"   ","bat":80}"""))
        assertNull(BatteryLinkProtocol.parseAnnounce("""{"magic":"BLNK","t":"announce","id":"n1"}"""))
        assertNull(BatteryLinkProtocol.parseAnnounce("""{"magic":"BLNK","t":"announce","id":"n1","bat":101}"""))
        assertNull(BatteryLinkProtocol.parseAnnounce("""{"magic":"BLNK","t":"announce","id":"n1","bat":-1}"""))
        assertNull(BatteryLinkProtocol.parseAnnounce("""{"magic":"BLNK","t":"announce","id":"n1","bat":"abc"}"""))
    }

    @Test
    fun parseAnnounceChgTypes() {
        assertFalse(BatteryLinkProtocol.parseAnnounce(announceJsonWithChg("0"))!!.chg)
        assertTrue(BatteryLinkProtocol.parseAnnounce(announceJsonWithChg("1"))!!.chg)
        assertTrue(BatteryLinkProtocol.parseAnnounce(announceJsonWithChg("\"true\""))!!.chg)
        assertTrue(BatteryLinkProtocol.parseAnnounce(announceJsonWithChg("\"1\""))!!.chg)
        assertFalse(BatteryLinkProtocol.parseAnnounce(announceJsonWithChg("\"false\""))!!.chg)
        assertFalse(BatteryLinkProtocol.parseAnnounce(announceJsonWithChg("\"maybe\""))!!.chg)
        assertTrue(BatteryLinkProtocol.parseAnnounce(announceJsonWithChg("1", "\"true\""))!!.ps)
    }

    @Test
    fun parseAnnounceDefaultsAndTimestampConversion() {
        val json = """{"magic":"BLNK","t":"announce","id":"node-default","bat":55,"ts":1700000000}"""
        val a = BatteryLinkProtocol.parseAnnounce(json)!!
        assertEquals("node-default", a.id)
        assertEquals(BatteryLinkProtocol.nodeHash("node-default"), a.nodeHash)
        assertEquals("设备", a.name)
        assertEquals("", a.model)
        assertEquals("", a.os)
        assertEquals(1, a.type)
        assertEquals(55, a.bat)
        assertFalse(a.chg)
        assertFalse(a.ps)
        assertEquals(-1.0f, a.temp, 0.0001f)
        assertEquals(1700000000000L, a.ts)
        assertTrue(a.peers.isEmpty())
        assertEquals("BLNK", a.magic)

        val stringBat = BatteryLinkProtocol.parseAnnounce(
            """{"magic":"ZXBAT","t":"announce","id":"node-string-bat","bat":"88"}"""
        )!!
        assertEquals(88, stringBat.bat)
        assertEquals(36.5f, BatteryLinkProtocol.parseAnnounce(announceJsonWithChg("0"))!!.temp, 0.0001f)
    }

    @Test
    fun parseAnnouncePeersOverLimitAndIllegalBatFiltering() {
        val peersJson = (0 until 10).joinToString(",") { """{"id":"p$it","bat":${50 + it},"chg":false}""" }
        val overLimit = """{"magic":"BLNK","t":"announce","id":"root","bat":80,"peers":[$peersJson]}"""
        val over = BatteryLinkProtocol.parseAnnounce(overLimit)!!
        assertEquals(8, over.peers.size)
        assertEquals("p0", over.peers[0].id)
        assertEquals("p7", over.peers[7].id)

        val filteredJson = """{
            "magic":"BLNK",
            "t":"announce",
            "id":"root-node",
            "bat":80,
            "peers":[
                {"id":"p0","bat":0,"chg":true},
                {"id":"p1","bat":101},
                {"id":"p2","bat":-1},
                {"id":"p3","bat":"abc"},
                {"id":"root-node","bat":90},
                {"id":"  ","bat":90},
                {"id":"p6","bat":100,"chg":1},
                {"id":"p7","bat":50,"chg":"true"},
                {"id":"p8","bat":80},
                {"id":"p9","bat":90}
            ]
        }"""
        val filtered = BatteryLinkProtocol.parseAnnounce(filteredJson)!!
        assertEquals(3, filtered.peers.size)
        assertEquals("p0", filtered.peers[0].id)
        assertEquals(0, filtered.peers[0].bat)
        assertTrue(filtered.peers[0].chg)
        assertEquals("p6", filtered.peers[1].id)
        assertEquals(100, filtered.peers[1].bat)
        assertTrue(filtered.peers[1].chg)
        assertEquals("p7", filtered.peers[2].id)
        assertEquals(50, filtered.peers[2].bat)
        assertTrue(filtered.peers[2].chg)
    }

    @Test
    fun buildAnnounceTruncatesAndCapsPeers() {
        val peers = (0 until 10).map { i ->
            BatteryLinkProtocol.RelayPeer(
                id = "peer-$i",
                name = "Name$i",
                model = "Model$i",
                type = 1,
                bat = 70,
                chg = false
            )
        }
        val json = BatteryLinkProtocol.buildAnnounce(
            nodeId = "zx-node-1",
            hash = -123456789,
            name = "N".repeat(40),
            model = "M".repeat(60),
            os = "O".repeat(60),
            type = 99,
            bat = 250,
            chg = true,
            ps = true,
            temp = 36.7f,
            peers = peers,
            magic = BatteryLinkProtocol.ZX_MAGIC
        ).toString()

        val parsed = BatteryLinkProtocol.parseAnnounce(json)!!
        assertEquals("zx-node-1", parsed.id)
        assertEquals(-123456789, parsed.nodeHash)
        assertEquals("N".repeat(24), parsed.name)
        assertEquals("M".repeat(40), parsed.model)
        assertEquals("O".repeat(40), parsed.os)
        assertEquals(1, parsed.type)
        assertEquals(100, parsed.bat)
        assertTrue(parsed.chg)
        assertTrue(parsed.ps)
        assertEquals(36.7f, parsed.temp, 0.01f)
        assertEquals(8, parsed.peers.size)
        assertEquals("peer-0", parsed.peers[0].id)
        assertEquals("peer-7", parsed.peers[7].id)
        assertEquals(BatteryLinkProtocol.ZX_MAGIC, parsed.magic)
    }

    private fun assertTrimException(expected: String, action: () -> Unit) {
        try {
            action()
            fail("Expected MediaTrimmer.TrimException containing: $expected")
        } catch (e: MediaTrimmer.TrimException) {
            assertTrue("userMsg=${e.userMsg}", e.userMsg.contains(expected))
        }
    }

    private fun announceJsonWithChg(chgLiteral: String, psLiteral: String = "false"): String =
        """{"magic":"BLNK","t":"announce","id":"chg-node","bat":77,"chg":$chgLiteral,"ps":$psLiteral,"temp":36.5,"ts":1700000000000}"""

    private data class Mp3FrameSpec(
        val pos: Long,
        val size: Int,
        val startMs: Double,
        val endMs: Double
    )

    private fun makeMp3Frames(frameCount: Int, padEveryOther: Boolean): Pair<List<Mp3FrameSpec>, ByteArray> {
        val out = ByteArrayOutputStream()
        val specs = ArrayList<Mp3FrameSpec>(frameCount)
        val frameDur = 1152.0 * 1000.0 / 44100.0
        var pos = 0L
        var start = 0.0
        for (i in 0 until frameCount) {
            val pad = if (padEveryOther && i % 2 == 1) 1 else 0
            val frame = ByteArray(417 + pad)
            frame[0] = 0xFF.toByte()
            frame[1] = 0xFB.toByte()
            frame[2] = (0x90 or (pad shl 1)).toByte()
            frame[3] = 0x00
            for (p in 4 until frame.size) {
                frame[p] = ((p + i * 7) and 0x3F).toByte()
            }
            specs.add(Mp3FrameSpec(pos, frame.size, start, start + frameDur))
            out.write(frame)
            pos += frame.size.toLong()
            start += frameDur
        }
        return specs to out.toByteArray()
    }

    private fun writeFakeWav(file: File, durationMs: Int): ByteArray {
        val sampleRate = 44100
        val channels = 2
        val bitsPerSample = 16
        val blockAlign = channels * bitsPerSample / 8
        val byteRate = sampleRate * blockAlign
        val totalFrames = durationMs * sampleRate / 1000
        val dataLen = totalFrames * blockAlign
        val bytes = ByteArray(44 + dataLen)
        val dataPos = 44

        putAscii(bytes, 0, "RIFF")
        putLe32(bytes, 4, 36 + dataLen)
        putAscii(bytes, 8, "WAVE")
        putAscii(bytes, 12, "fmt ")
        putLe32(bytes, 16, 16)
        putLe16(bytes, 20, 1)
        putLe16(bytes, 22, channels)
        putLe32(bytes, 24, sampleRate)
        putLe32(bytes, 28, byteRate)
        putLe16(bytes, 32, blockAlign)
        putLe16(bytes, 34, bitsPerSample)
        putAscii(bytes, 36, "data")
        putLe32(bytes, 40, dataLen)

        for (frame in 0 until totalFrames) {
            for (ch in 0 until channels) {
                val sample = ((frame * 31 + ch * 1009) and 0xFFFF)
                putLe16(bytes, dataPos + frame * blockAlign + ch * 2, sample)
            }
        }
        writeAll(file, bytes)
        return bytes
    }

    private fun putAscii(buf: ByteArray, offset: Int, value: String) {
        for (i in value.indices) {
            buf[offset + i] = value[i].code.toByte()
        }
    }

    private fun putLe16(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }

    private fun putLe32(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 2] = ((value ushr 16) and 0xFF).toByte()
        buf[offset + 3] = ((value ushr 24) and 0xFF).toByte()
    }

    private fun getLe16(buf: ByteArray, offset: Int): Int =
        (buf[offset].toInt() and 0xFF) or ((buf[offset + 1].toInt() and 0xFF) shl 8)

    private fun getLe32(buf: ByteArray, offset: Int): Int =
        (buf[offset].toInt() and 0xFF) or
            ((buf[offset + 1].toInt() and 0xFF) shl 8) or
            ((buf[offset + 2].toInt() and 0xFF) shl 16) or
            ((buf[offset + 3].toInt() and 0xFF) shl 24)

    private fun writeAll(file: File, bytes: ByteArray) {
        val out = FileOutputStream(file)
        try {
            out.write(bytes)
            out.flush()
        } finally {
            out.close()
        }
    }

    private fun readAll(file: File): ByteArray {
        val len = file.length()
        if (len > Int.MAX_VALUE.toLong()) throw IllegalStateException("File too large: $file")
        val raf = RandomAccessFile(file, "r")
        try {
            val bytes = ByteArray(len.toInt())
            raf.readFully(bytes)
            return bytes
        } finally {
            raf.close()
        }
    }

    private fun createTempDir(prefix: String): File {
        val dir = File(
            System.getProperty("java.io.tmpdir"),
            "hy4_${prefix}_${System.currentTimeMillis()}_${System.nanoTime()}"
        )
        if (!dir.mkdirs()) throw IllegalStateException("Cannot create temp dir: $dir")
        return dir
    }

    private fun deleteDir(dir: File) {
        if (!dir.exists()) return
        val children = dir.listFiles()
        if (children != null) {
            for (child in children) {
                deleteDir(child)
            }
        }
        if (!dir.delete()) dir.deleteOnExit()
    }
}
