package com.zhaoxi.app

import com.zhaoxi.app.transfer.NearbyCore
import com.zhaoxi.app.transfer.NearbyProtocol
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

class NearbyTransferTest {

    private class MemStore(val slowMsPerChunk: Long = 0L) : NearbyCore.OpenSink {
        val committed = ConcurrentHashMap<String, Pair<ByteArray, String>>()
        val aborted = AtomicInteger(0)

        override fun open(name: String, mime: String): NearbyCore.SinkHandle {
            val safe = NearbyProtocol.safeFileName(name)
            val bos = java.io.ByteArrayOutputStream()
            val key = "${UUID.randomUUID()}_$safe"
            return object : NearbyCore.SinkHandle {
                override val output: OutputStream = object : OutputStream() {
                    override fun write(b: ByteArray, off: Int, len: Int) {
                        if (slowMsPerChunk > 0) Thread.sleep(slowMsPerChunk)
                        bos.write(b, off, len)
                    }
                    override fun write(b: Int) { bos.write(b) }
                }
                override fun commit(): Any {
                    committed[key] = bos.toByteArray() to safe
                    return "saved://$key"
                }
                override fun abort() { aborted.incrementAndGet() }
            }
        }
    }

    private fun tmpFile(bytes: ByteArray, ext: String = ".bin"): File {
        val f = File.createTempFile("zx_nearby_test_", ext)
        f.deleteOnExit()
        FileOutputStream(f).use { it.write(bytes) }
        return f
    }

    private fun waitUntil(timeoutMs: Long = 6000L, cond: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (cond()) return true
            Thread.sleep(40)
        }
        return cond()
    }

    private fun makeCore(name: String): NearbyCore =
        NearbyCore("fp_${name}_${UUID.randomUUID().toString().take(6)}", name, "TestDevice", "mobile").apply {
            start(preferredPort = 0, multicast = false)
        }

    private fun rawPost(port: Int, path: String, body: ByteArray): Pair<Int, String> {
        val s = Socket()
        s.connect(InetSocketAddress("127.0.0.1", port), 3000)
        s.soTimeout = 5000
        try {
            NearbyProtocol.writePostRequest(s.getOutputStream(), path, body)
            val res = NearbyProtocol.readClientResponse(s.getInputStream())
            return res.code to String(res.body, StandardCharsets.UTF_8)
        } finally {
            s.close()
        }
    }

    @Test
    fun manualAddressRegistersBothDirections() {
        val a = makeCore("小明手机")
        val b = makeCore("小刚电脑")
        try {
            val (ok, msg) = a.addPeerByAddress("127.0.0.1:${b.httpPort}")
            assertTrue("$msg", ok)
            assertTrue(a.peersList().any { it.info.alias == "小刚电脑" })
            assertTrue(b.peersList().any { it.info.alias == "小明手机" })
            assertTrue(a.peersList().none { it.host == "127.0.0.1" && it.info.fingerprint == a.fingerprint })
            val (badOk, _) = a.addPeerByAddress("127.0.0.1:1")
            assertFalse(badOk)
        } finally {
            a.stop(); b.stop()
        }
    }

    @Test
    fun confirmPartialRejectQuickSaveAndPinFlows() {
        val a = makeCore("Alice")
        val b = makeCore("Bob")
        val store = MemStore()
        b.storage = store
        b.setReceiverOptions(quickSave = false, pin = "")
        try {
            val d1 = ByteArray(80 * 1024) { (it % 97).toByte() }
            val d2 = ByteArray(50 * 1024) { (it % 53).toByte() }
            val e1 = NearbyCore.OutgoingEntry(name = "第一份 报告.pdf", mime = "application/pdf", size = d1.size.toLong(), file = tmpFile(d1))
            val e2 = NearbyCore.OutgoingEntry(name = "第二份照片.jpg", mime = "image/jpeg", size = d2.size.toLong(), file = tmpFile(d2))

            // 1) 手动确认 + 部分接收
            val t1 = Thread { a.sendBatchBlocking("127.0.0.1", b.httpPort, listOf(e1, e2), labelPeer = b.alias) }
            t1.start()
            assertTrue("应弹出接收确认", waitUntil { b.pendingPrompts().isNotEmpty() })
            val prompt = b.pendingPrompts().first()
            assertEquals("Alice", prompt.from.alias)
            assertEquals(2, prompt.files.size)
            assertTrue(prompt.files.any { it.fileName == "第一份 报告.pdf" })
            b.answerPrompt(prompt.sessionId, setOf(e1.id))
            t1.join(15_000L)

            assertEquals(1, store.committed.size)
            val saved = store.committed.values.first()
            assertEquals("第一份 报告.pdf", saved.second)
            assertTrue(saved.first.contentEquals(d1))
            val aItems = a.itemsList().sortedBy { it.name }
            assertEquals(2, aItems.size)
            val i1 = aItems.first { it.name == e1.name }
            val i2 = aItems.first { it.name == e2.name }
            assertEquals(NearbyCore.Status.DONE, i1.status)
            assertEquals(NearbyCore.Status.CANCELLED, i2.status)

            // 2) 对方拒绝
            val beforeCommitted = store.committed.size
            val t2 = Thread { a.sendBatchBlocking("127.0.0.1", b.httpPort, listOf(e1), labelPeer = b.alias) }
            t2.start()
            assertTrue(waitUntil { b.pendingPrompts().isNotEmpty() })
            b.answerPrompt(b.pendingPrompts().first().sessionId, emptySet())
            t2.join(10_000L)
            assertEquals(beforeCommitted, store.committed.size)
            assertTrue(a.itemsList().first { it.status == NearbyCore.Status.CANCELLED && it.message.contains("拒绝") } != null)

            // 3) PIN 校验：错 PIN 直接 401，不弹窗；对 PIN 走确认并成功
            b.setReceiverOptions(quickSave = false, pin = "2468")
            a.sendBatchBlocking("127.0.0.1", b.httpPort, listOf(e2), pin = "0000")
            assertTrue(a.itemsList().first { it.name == e2.name && it.status == NearbyCore.Status.ERROR && it.message.contains("PIN") } != null)
            assertTrue(b.pendingPrompts().isEmpty())

            val t3 = Thread { a.sendBatchBlocking("127.0.0.1", b.httpPort, listOf(e2), pin = "2468") }
            t3.start()
            assertTrue(waitUntil { b.pendingPrompts().isNotEmpty() })
            b.answerPrompt(b.pendingPrompts().first().sessionId, setOf(e2.id))
            t3.join(15_000L)
            assertTrue(store.committed.values.any { it.first.contentEquals(d2) })
        } finally {
            a.stop(); b.stop()
        }
    }

    @Test
    fun quickSaveAndTrustedDeviceSkipPrompt() {
        val a = makeCore("A")
        val b = makeCore("B")
        val store = MemStore()
        b.storage = store
        try {
            b.setReceiverOptions(quickSave = true, pin = "")
            val data = ByteArray(20 * 1024) { (it % 31).toByte() }
            val ok = a.sendBatchBlocking("127.0.0.1", b.httpPort, listOf(NearbyCore.OutgoingEntry(name = "quick.txt", mime = "text/plain", size = data.size.toLong(), file = tmpFile(data))))
            assertTrue(ok)
            assertTrue(b.pendingPrompts().isEmpty())
            assertTrue(store.committed.values.any { it.first.contentEquals(data) })

            // 信任设备（指纹在白名单）免确认
            store.committed.clear()
            b.setReceiverOptions(quickSave = false, pin = "", trusted = setOf(a.fingerprint))
            val ok2 = a.sendBatchBlocking("127.0.0.1", b.httpPort, listOf(NearbyCore.OutgoingEntry(name = "trusted.txt", mime = "text/plain", size = data.size.toLong(), file = tmpFile(data))))
            assertTrue(ok2)
            assertTrue(b.pendingPrompts().isEmpty())
            assertEquals(1, store.committed.size)
        } finally {
            a.stop(); b.stop()
        }
    }

    @Test
    fun checksumMismatchReturns422AndDeletesPartialAndBadTokenRejected() {
        val b = makeCore("B")
        val store = MemStore()
        b.storage = store
        b.setReceiverOptions(quickSave = true, pin = "")
        try {
            val payload = ByteArray(64 * 1024) { (it % 11).toByte() }
            val info = JSONObject()
                .put("alias", "伪造来源").put("version", NearbyProtocol.PROTOCOL_VERSION).put("deviceModel", "PC")
                .put("deviceType", "desktop").put("fingerprint", "fake_fp_1").put("port", NearbyProtocol.DEFAULT_PORT).put("protocol", "http")
            val fid = "fileA"
            val wrongSha = "0".repeat(64)
            val body = JSONObject().put("info", info).put(
                "files", JSONObject().put(fid, JSONObject().put("id", fid).put("fileName", "../../etc/bad.bin").put("size", payload.size).put("fileType", "application/octet-stream").put("sha256", wrongSha))
            )
            val (prepCode, prepText) = rawPost(b.httpPort, "${NearbyProtocol.API}/prepare-upload", body.toString().toByteArray())
            assertEquals(200, prepCode)
            val prep = JSONObject(prepText)
            val sid = prep.getString("sessionId")
            val token = prep.getJSONObject("files").getString(fid)

            // 错误 token → 403
            val badToken = rawPost(b.httpPort, "${NearbyProtocol.API}/upload" + NearbyProtocol.buildQuery(mapOf("sessionId" to sid, "fileId" to fid, "token" to "wrong")), payload)
            assertEquals(403, badToken.first)
            assertEquals(0, store.committed.size)

            // 正确 token 但 SHA-256 不符 → 422 且清掉半成品
            val up = rawPost(b.httpPort, "${NearbyProtocol.API}/upload" + NearbyProtocol.buildQuery(mapOf("sessionId" to sid, "fileId" to fid, "token" to token)), payload)
            assertEquals(422, up.first)
            assertEquals(0, store.committed.size)
            assertEquals(1, store.aborted.get())
            assertTrue(b.itemsList().any { it.status == NearbyCore.Status.ERROR && it.message.contains("校验不一致") })

            // safeFileName 防目录穿越
            assertEquals("bad.bin", NearbyProtocol.safeFileName("../../etc/bad.bin"))
        } finally {
            b.stop()
        }
    }

    @Test
    fun cancelMidTransferPropagatesToReceiverAndCleansPartial() {
        val a = makeCore("Sender")
        val b = makeCore("Receiver")
        val store = MemStore(slowMsPerChunk = 30L) // 故意放慢接收写盘便于中途取消
        b.storage = store
        b.setReceiverOptions(quickSave = true, pin = "")
        try {
            val big = ByteArray(6 * 1024 * 1024) { (it % 251).toByte() }
            val f = tmpFile(big)
            var sendResult = true
            val t = Thread {
                sendResult = a.sendBatchBlocking("127.0.0.1", b.httpPort, listOf(NearbyCore.OutgoingEntry(name = "big.mp4", mime = "video/mp4", size = big.size.toLong(), file = f)))
            }
            t.start()
            assertTrue(waitUntil(5000L) { b.itemsList().any { it.status == NearbyCore.Status.TRANSFERRING && it.transferred > 0L } })
            val aItem = a.itemsList().first()
            a.cancelItem(aItem.id)
            t.join(10_000L)
            assertFalse(sendResult)
            assertTrue(a.itemsList().all { it.status == NearbyCore.Status.CANCELLED })
            assertTrue("接收端应收到取消并标记 CANCELLED", waitUntil(5000L) { b.itemsList().all { it.status == NearbyCore.Status.CANCELLED } })
            assertTrue("半成品必须被清理", waitUntil(5000L) { store.aborted.get() >= 1 && store.committed.isEmpty() })
        } finally {
            a.stop(); b.stop()
        }
    }

    @Test
    fun browserLinkShareHtmlPrepareAndDownloadWork() {
        val b = makeCore("链接分享设备")
        try {
            val bytes = "朝夕局域网链接分享测试内容".toByteArray(StandardCharsets.UTF_8)
            val sid = b.startShareLink(
                listOf(NearbyCore.SharedSource("f1", "实验记录 2026.txt", bytes.size.toLong(), "text/plain", openStream = { ByteArrayInputStream(bytes) }))
            )
            assertTrue(sid.isNotEmpty())
            assertTrue(b.activeShareUrl().contains("127.0.0.1") || b.activeShareUrl().contains("http://"))

            // 浏览器 GET HTML 页面
            val pageUrl = "http://127.0.0.1:${b.httpPort}/?s=$sid"
            val html = String(URL(pageUrl).readBytes(), StandardCharsets.UTF_8)
            assertTrue(html.contains("实验记录 2026.txt"))
            assertTrue(html.contains("sessionId=$sid"))

            // 浏览器 GET 二进制文件
            val dlBytes = URL("http://127.0.0.1:${b.httpPort}${NearbyProtocol.API}/download?sessionId=$sid&fileId=f1").readBytes()
            assertTrue(dlBytes.contentEquals(bytes))

            // 自研协议接口 prepare-download 校验
            val (code, jsonStr) = rawPost(b.httpPort, "${NearbyProtocol.API}/prepare-download?sessionId=$sid", ByteArray(0))
            assertEquals(200, code)
            val json = JSONObject(jsonStr)
            assertEquals("链接分享设备", json.getJSONObject("info").getString("alias"))
            assertEquals(sid, json.getString("sessionId"))

            // 带 PIN 的链接分享：无 PIN 401，带 PIN 200
            val sidPin = b.startShareLink(
                listOf(NearbyCore.SharedSource("p1", "secret.txt", bytes.size.toLong(), "text/plain", openStream = { ByteArrayInputStream(bytes) })),
                pin = "8888"
            )
            assertEquals(401, URL("http://127.0.0.1:${b.httpPort}/?s=$sidPin").openConnection().let { (it as HttpURLConnection).responseCode })
            val okBytes = URL("http://127.0.0.1:${b.httpPort}${NearbyProtocol.API}/download?sessionId=$sidPin&fileId=p1&pin=8888").readBytes()
            assertTrue(okBytes.contentEquals(bytes))
        } finally {
            b.stop()
        }
    }

    @Test
    fun protocolCodecRoundTripAndValidation() {
        val info = NearbyProtocol.PeerInfo("香蕉", "Pixel", "mobile", "fp123", NearbyProtocol.DEFAULT_PORT)
        val back = NearbyProtocol.PeerInfo.fromJson(info.toJson(true))!!
        assertEquals(info.alias, back.alias)
        assertEquals(info.fingerprint, back.fingerprint)

        val q = mapOf("pin" to "12 34", "name" to "中文文件 名.txt")
        val (p, parsed) = NearbyProtocol.parseQuery("/api/test" + NearbyProtocol.buildQuery(q))
        assertEquals("/api/test", p)
        assertEquals(q["name"], parsed["name"])

        val badSha = JSONObject().put("a", JSONObject().put("fileName", "x.txt").put("size", 1).put("sha256", "zz"))
        assertEquals(null, NearbyProtocol.parseOffers(badSha))
    }
}
