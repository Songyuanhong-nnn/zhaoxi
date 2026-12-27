package com.zhaoxi.app

import com.zhaoxi.app.remote.RemoteFileIo
import com.zhaoxi.app.remote.RemoteFileProtocol
import com.zhaoxi.app.remote.RemoteProtocol
import com.zhaoxi.app.remote.TrackpadEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

/** v2.8.0：双端文件互传协议 / 流传输 / 平板横屏触控板适配。 */
class V280FileTransferTest {

    @Test fun handshakeRoundTripWithChineseNameAndMime() {
        val sha = RemoteFileProtocol.sha256Of("hello".toByteArray())
        assertEquals(64, sha.length)
        val line = RemoteFileProtocol.handshake("8899", 5L, "实验报告 2026.pdf", "application/pdf", sha)
        val h = RemoteFileProtocol.parseHandshake(line)
        assertNotNull(h)
        assertEquals("8899", h!!.pin)
        assertEquals(5L, h.size)
        assertEquals("实验报告 2026.pdf", h.name)
        assertEquals("application/pdf", h.mime)
        assertEquals(sha, h.sha256)
        assertNull(RemoteFileProtocol.validate(h, "8899"))
        assertEquals(RemoteFileProtocol.ERR_PIN, RemoteFileProtocol.validate(h, "1234"))
    }

    @Test fun safeNameStripsPathAndIllegalChars() {
        assertEquals("report.pdf", RemoteFileProtocol.safeName("../../etc/passwd/report.pdf"))
        assertEquals("b.txt", RemoteFileProtocol.safeName("a\\b.txt"))
        assertEquals("file", RemoteFileProtocol.safeName("  |  "))
        assertEquals(120, RemoteFileProtocol.safeName("x".repeat(300)).length)
    }

    @Test fun handshakeRejectsMalformedAndTooLarge() {
        val sha = RemoteFileProtocol.sha256Of("x".toByteArray())
        assertNull(RemoteFileProtocol.parseHandshake("BAD|8899|PUT|1|eA==|eA==|$sha"))
        assertNull(RemoteFileProtocol.parseHandshake(RemoteFileProtocol.handshake("88", 10L, "a.txt", "text/plain", sha)))
        assertNull(RemoteFileProtocol.parseHandshake(RemoteFileProtocol.handshake("8899", -1L, "a.txt", "text/plain", sha)))
        assertNull(RemoteFileProtocol.parseHandshake(RemoteFileProtocol.handshake("8899", RemoteFileProtocol.MAX_FILE_SIZE + 1, "a.txt", "text/plain", sha)))
        assertNull(RemoteFileProtocol.parseHandshake(RemoteFileProtocol.handshake("8899", 10L, "a.txt", "text/plain", "badsha")))
    }

    @Test fun mimeKindAndSaveSubdir() {
        assertEquals(RemoteFileProtocol.Kind.IMAGE, RemoteFileProtocol.kindOf("image/heic"))
        assertEquals(RemoteFileProtocol.Kind.IMAGE, RemoteFileProtocol.kindOf("", "photo.JPG"))
        assertEquals(RemoteFileProtocol.Kind.VIDEO, RemoteFileProtocol.kindOf("video/mp4"))
        assertEquals(RemoteFileProtocol.Kind.VIDEO, RemoteFileProtocol.kindOf("", "clip.mov"))
        assertEquals(RemoteFileProtocol.Kind.DOC, RemoteFileProtocol.kindOf("application/pdf"))
        assertEquals(RemoteFileProtocol.Kind.DOC, RemoteFileProtocol.kindOf("", "成绩单.xlsx"))
        assertEquals(RemoteFileProtocol.Kind.OTHER, RemoteFileProtocol.kindOf("application/octet-stream", "bin.dat"))
        assertEquals("Pictures/Zhaoxi", RemoteFileProtocol.saveSubdir(RemoteFileProtocol.Kind.IMAGE))
        assertEquals("Movies/Zhaoxi", RemoteFileProtocol.saveSubdir(RemoteFileProtocol.Kind.VIDEO))
        assertEquals("Download/Zhaoxi", RemoteFileProtocol.saveSubdir(RemoteFileProtocol.Kind.DOC))
    }

    @Test fun formatSizeIsHumanReadable() {
        assertEquals("512 B", RemoteFileProtocol.formatSize(512L))
        assertEquals("1.5 KB", RemoteFileProtocol.formatSize(1536L))
        assertEquals("2.0 MB", RemoteFileProtocol.formatSize(2L * 1024 * 1024))
        assertEquals("1.00 GB", RemoteFileProtocol.formatSize(1024L * 1024 * 1024))
    }

    @Test fun helloReplyStaysBackwardCompatibleAndCarriesFilePort() {
        val old = RemoteProtocol.parseHelloReply("OK|Xiaomi 15|1")
        assertTrue(old.ok); assertEquals("Xiaomi 15", old.peerName); assertTrue(old.accessibility)
        assertEquals(0, old.filePort); assertEquals("", old.rom)
        val full = RemoteProtocol.parseHelloReply("OK|HUAWEI Mate 70|0|47812|华为 HarmonyOS 5.0")
        assertTrue(full.ok); assertFalse(full.accessibility)
        assertEquals(47812, full.filePort); assertEquals("华为 HarmonyOS 5.0", full.rom)
        val hello = RemoteProtocol.hello("8899", "HUAWEI MatePad Pro", 51234)
        assertEquals("HELLO 8899 HUAWEI_MatePad_Pro 51234", hello)
        assertEquals("HELLO 8899 Phone", RemoteProtocol.hello("8899", "Phone"))
    }

    @Test fun fnotifyCommandParsesAndIsRecognized() {
        val cmd = RemoteProtocol.fnotifyCmd("微信文件.pdf", "application/pdf", 2048L)
        val parsed = RemoteProtocol.parseCommand(cmd)
        assertNotNull(parsed)
        assertEquals(RemoteProtocol.CMD_FNOTIFY, parsed!!.first)
        val info = RemoteProtocol.parseFnotify(parsed.second)
        assertNotNull(info)
        assertEquals("微信文件.pdf", info!!.first)
        assertEquals("application/pdf", info.second)
        assertEquals(2048L, info.third)
        assertNull(RemoteProtocol.parseCommand("fnotify bad 1"))
    }

    @Test fun fileIoFixedLengthRoundTripAndShaVerify() {
        val payload = ByteArray(RemoteFileProtocol.CHUNK_SIZE * 2 + 777) { (it % 251).toByte() }
        val expected = RemoteFileProtocol.sha256Of(payload)
        val wire = ByteArrayOutputStream()
        RemoteFileIo.sendBody(ByteArrayInputStream(payload), wire, payload.size.toLong(), { false }) {}
        val sent = wire.toByteArray()
        assertEquals(payload.size, sent.size)
        val progress = ArrayList<Long>()
        val out = ByteArrayOutputStream()
        val (got, sha) = RemoteFileIo.receiveBody(ByteArrayInputStream(sent), out, payload.size.toLong(), { false }) { progress.add(it) }
        assertEquals(payload.size.toLong(), got)
        assertEquals(expected, sha)
        assertTrue(out.toByteArray().contentEquals(payload))
        assertTrue(progress.isNotEmpty() && progress.last() == payload.size.toLong())
    }

    @Test fun fileIoPartialReadsStillFillExactLength() {
        val chunks = listOf("abc".toByteArray(), "de".toByteArray(), "fghi".toByteArray())
        var idx = 0
        val input = object : java.io.InputStream() {
            override fun read(): Int = throw UnsupportedOperationException()
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (idx >= chunks.size) return -1
                val c = chunks[idx++]
                val n = minOf(len, c.size)
                System.arraycopy(c, 0, b, off, n)
                return n
            }
        }
        val buf = ByteArray(20)
        assertEquals(9, RemoteFileIo.readFully(input, buf, 0, 9))
        assertEquals("abcdefghi", String(buf, 0, 9, Charsets.UTF_8))
    }

    @Test fun fileIoCancelStopsTransfer() {
        val flag = AtomicBoolean(true)
        val out = ByteArrayOutputStream()
        try {
            RemoteFileIo.sendBody(ByteArrayInputStream("hello".toByteArray()), out, 5L, { flag.get() }) {}
            org.junit.Assert.fail("cancelled send should throw")
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("CANCELLED"))
        }
        assertEquals(0, out.size())
    }

    @Test fun tabletLandscapeUniformScaleKeepsCursorSensitivityEqual() {
        // 横屏平板：1200 x 400，手指横 / 竖各移 80px，光标增量应一致
        val e = TrackpadEngine(1200f, 400f)
        e.uniformScale = true
        e.begin(400f, 200f, 0L, 10f)
        val dx = 80f / 400f * TrackpadEngine.SENSITIVITY
        e.frame(listOf(Triple(0, 480f, 200f)), 30L)
        assertEquals(0.5f + dx, e.cursorX, 0.0001f)
        assertEquals(0.5f, e.cursorY, 0.0001f)
        e.end(60L)

        val e2 = TrackpadEngine(1200f, 400f)
        e2.uniformScale = true
        e2.begin(400f, 200f, 0L, 10f)
        e2.frame(listOf(Triple(0, 400f, 280f)), 30L)
        assertEquals(0.5f, e2.cursorX, 0.0001f)
        assertEquals(0.5f + dx, e2.cursorY, 0.0001f)
        e2.end(60L)
    }

    @Test fun realSocketHandshakeAndBinaryTransferWithPinCheck() {
        val payload = "双端互传测试: 照片/视频/文档".toByteArray(Charsets.UTF_8)
        val sha = RemoteFileProtocol.sha256Of(payload)
        val ss = ServerSocket(0)
        val port = ss.localPort
        val server = Thread {
            val s = ss.accept()
            s.soTimeout = 5000
            try {
                val reader = s.getInputStream().bufferedReader(Charsets.UTF_8)
                val writer = s.getOutputStream().bufferedWriter(Charsets.UTF_8)
                val h = RemoteFileProtocol.parseHandshake(reader.readLine() ?: "")
                val err = if (h == null) RemoteFileProtocol.ERR_FORMAT else RemoteFileProtocol.validate(h, "8899")
                if (err != null) {
                    writer.write("ERR $err\n"); writer.flush()
                } else {
                    writer.write("OK\n"); writer.flush()
                    val (got, gotSha) = RemoteFileIo.receiveBody(s.getInputStream(), ByteArrayOutputStream(), h!!.size, { false }) {}
                    if (got == h.size && gotSha == h.sha256) {
                        writer.write("OK DONE|$gotSha\n"); writer.flush()
                    } else {
                        writer.write("ERR ${RemoteFileProtocol.ERR_HASH}\n"); writer.flush()
                    }
                }
            } finally {
                runCatching { s.close() }
            }
        }.apply { isDaemon = true; start() }

        val c = Socket()
        c.connect(InetSocketAddress("127.0.0.1", port), 3000)
        c.soTimeout = 5000
        val reader = c.getInputStream().bufferedReader(Charsets.UTF_8)
        val writer = c.getOutputStream().bufferedWriter(Charsets.UTF_8)
        writer.write(RemoteFileProtocol.handshake("8899", payload.size.toLong(), "测试.txt", "text/plain", sha) + "\n")
        writer.flush()
        assertEquals("OK", reader.readLine())
        RemoteFileIo.sendBody(ByteArrayInputStream(payload), c.getOutputStream(), payload.size.toLong(), { false }) {}
        assertTrue(reader.readLine()!!.startsWith("OK DONE|"))
        runCatching { c.close() }
        server.join(3000)

        // 错误配对码必须被拒绝
        val ss2 = ServerSocket(0)
        val server2 = Thread {
            val s = ss2.accept()
            val reader = s.getInputStream().bufferedReader(Charsets.UTF_8)
            val h = RemoteFileProtocol.parseHandshake(reader.readLine() ?: "")
            val err = if (h == null) RemoteFileProtocol.ERR_FORMAT else RemoteFileProtocol.validate(h, "8899")
            val out = s.getOutputStream().bufferedWriter(Charsets.UTF_8)
            out.write("ERR ${err ?: "UNEXPECTED"}\n"); out.flush()
            runCatching { s.close() }
        }.apply { isDaemon = true; start() }
        val c2 = Socket()
        c2.connect(InetSocketAddress("127.0.0.1", ss2.localPort), 3000)
        c2.soTimeout = 3000
        val w2 = c2.getOutputStream().bufferedWriter(Charsets.UTF_8)
        w2.write(RemoteFileProtocol.handshake("0000", 1L, "a.txt", "text/plain", sha) + "\n"); w2.flush()
        assertEquals("ERR PIN", c2.getInputStream().bufferedReader(Charsets.UTF_8).readLine())
        runCatching { c2.close() }
        server2.join(3000)
        runCatching { ss.close(); ss2.close() }
    }
}
