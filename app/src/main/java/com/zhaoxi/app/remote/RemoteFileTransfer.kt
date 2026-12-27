package com.zhaoxi.app.remote

import android.bluetooth.BluetoothDevice
import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/** 发送目标：与远控相同的局域网或已配对蓝牙。 */
sealed class FileTarget {
    data class Lan(val host: String, val port: Int) : FileTarget()
    data class Bt(val device: BluetoothDevice) : FileTarget()
}

/** 待发送来源：系统选择器 / 微信 QQ 分享的 Uri、已接收文件、直读目录的文件。 */
sealed class SendSource {
    data class UriSource(val uri: Uri) : SendSource()
    data class SavedSource(val saved: SavedFile) : SendSource()
    data class FileSource(val file: File) : SendSource()
}

/** 纯 JVM 流传输工具：定长、分块、可取消、可单测（不依赖 Android Context）。 */
object RemoteFileIo {
    /** 从输入流精确读满 len 字节；提前 EOF 返回已读字节数。 */
    fun readFully(input: InputStream, buf: ByteArray, off: Int, len: Int): Int {
        var got = 0
        while (got < len) {
            val n = try {
                input.read(buf, off + got, len - got)
            } catch (e: IOException) {
                return got
            }
            if (n < 0) break
            got += n
        }
        return got
    }

    /**
     * 发送定长二进制体。每块回调 progress，取消时抛 IOException。
     * 不使用 shutdownOutput，使 TCP 与蓝牙 RFCOMM 走同一逻辑。
     */
    private const val PROGRESS_STEP = 512L * 1024L

    fun sendBody(
        input: InputStream,
        output: OutputStream,
        size: Long,
        cancelled: () -> Boolean,
        progress: (Long) -> Unit
    ) {
        val buf = ByteArray(RemoteFileProtocol.CHUNK_SIZE)
        var sent = 0L
        var lastEmit = 0L
        while (sent < size) {
            if (cancelled()) throw IOException("CANCELLED")
            val want = (size - sent).coerceAtMost(buf.size.toLong()).toInt()
            val n = input.read(buf, 0, want)
            if (n < 0) throw IOException("EOF")
            output.write(buf, 0, n)
            output.flush()
            sent += n
            if (sent - lastEmit >= PROGRESS_STEP || sent == size) {
                lastEmit = sent
                progress(sent)
            }
        }
    }

    /** 接收定长二进制体并逐步计算 SHA-256；返回实际收到的 SHA 与字节数。 */
    fun receiveBody(
        input: InputStream,
        output: OutputStream,
        size: Long,
        cancelled: () -> Boolean,
        progress: (Long) -> Unit
    ): Pair<Long, String> {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(RemoteFileProtocol.CHUNK_SIZE)
        var got = 0L
        var lastEmit = 0L
        while (got < size) {
            if (cancelled()) throw IOException("CANCELLED")
            val want = (size - got).coerceAtMost(buf.size.toLong()).toInt()
            val n = readFully(input, buf, 0, want)
            if (n <= 0) throw IOException("EOF")
            output.write(buf, 0, n)
            output.flush()
            md.update(buf, 0, n)
            got += n
            if (got - lastEmit >= PROGRESS_STEP || got == size) {
                lastEmit = got
                progress(got)
            }
        }
        return got to md.digest().joinToString("") { "%02x".format(it) }
    }
}

/**
 * 双向文件传输引擎（两端共用）：
 * - [send] 主动连对方的文件服务端口，发送握手行 + 定长二进制 + 读最终回执；
 * - [handleIncoming] 由两端的文件服务调用，校验配对码、落盘、校验 SHA-256 并回执。
 * 所有网络 I/O 都在调用方提供的后台线程中执行，进度回调通过 [onUpdate] 抛出。
 */
object RemoteFileTransfer {
    enum class Direction { SEND, RECEIVE }
    enum class Status { WAITING, TRANSFERRING, DONE, ERROR, CANCELLED }

    data class Item(
        val id: String = UUID.randomUUID().toString().take(8),
        val name: String,
        val mime: String,
        val size: Long,
        var transferred: Long = 0L,
        val direction: Direction,
        val peerName: String,
        var status: Status = Status.WAITING,
        var error: String = "",
        var saved: SavedFile? = null,
        var source: SendSource? = null,
        val startedAt: Long = System.currentTimeMillis()
    )

    @Volatile var onUpdate: ((Item) -> Unit)? = null
    @Volatile var pinProvider: (() -> String)? = null
    @Volatile var selfName: (() -> String)? = null
    @Volatile var onIncomingFile: ((Item) -> Unit)? = null
    /** 来自微信 / QQ / WPS 等 App 的「分享到朝夕」待发队列（Activity 收到后缓存）。 */
    val pendingShared = ArrayList<SendSource>()

    private val cancels = ConcurrentHashMap<String, AtomicBoolean>()
    private val sockets = ConcurrentHashMap<String, () -> Unit>()

    fun cancel(id: String) {
        cancels[id]?.set(true)
        runCatching { sockets[id]?.invoke() }
    }

    fun isActive(id: String): Boolean = cancels.containsKey(id)

    private fun emit(item: Item) {
        runCatching { onUpdate?.invoke(item) }
    }

    private fun finishItem(item: Item) {
        cancels.remove(item.id)
        sockets.remove(item.id)
        emit(item)
    }

    /** 解析来源为本地缓存文件，返回 File 与元信息。 */
    private fun resolveSource(context: Context, source: SendSource): Triple<File, String, String>? {
        return when (source) {
            is SendSource.FileSource -> {
                val f = source.file
                if (!f.isFile) null else Triple(f, RemoteFileProtocol.safeName(f.name), RemoteFileStore.guessMime(f.name))
            }
            is SendSource.SavedSource -> {
                val s = source.saved
                val f = s.file ?: RemoteFileStore.copyToCache(context, s.uri ?: return null, s.name) ?: return null
                Triple(f, RemoteFileProtocol.safeName(s.name), s.mime.ifBlank { RemoteFileStore.guessMime(s.name) })
            }
            is SendSource.UriSource -> {
                val p = RemoteFileStore.resolve(context, source.uri) ?: return null
                val f = RemoteFileStore.copyToCache(context, source.uri, p.name) ?: return null
                Triple(f, p.name, p.mime)
            }
        }
    }

    /** 主动发送一个文件，返回传输项（异步进行，进度通过 onUpdate 回调）。 */
    fun send(
        context: Context, target: FileTarget, source: SendSource, peerName: String,
        onBeforeConnect: ((name: String, mime: String, size: Long) -> Unit)? = null
    ): Item? {
        val resolved = resolveSource(context, source) ?: return null
        val (file, name, mime) = resolved
        val size = file.length()
        if (size <= 0L || size > RemoteFileProtocol.MAX_FILE_SIZE) return null
        runCatching { onBeforeConnect?.invoke(name, mime, size) }
        val item = Item(name = name, mime = mime, size = size, direction = Direction.SEND, peerName = peerName, source = source)
        val pin = runCatching { pinProvider?.invoke() }.getOrNull().orEmpty()
        if (RemoteProtocol.pin4(pin).length != 4) {
            item.status = Status.ERROR
            item.error = RemoteFileProtocol.ERR_PIN
            emit(item)
            return item
        }
        cancels[item.id] = AtomicBoolean(false)
        emit(item)
        Thread({ runSend(context, target, file, name, mime, size, pin, item) }, "zhaoxi-file-send-${item.id}").apply {
            isDaemon = true
            start()
        }
        return item
    }

    private fun runSend(
        context: Context, target: FileTarget, file: File, name: String, mime: String,
        size: Long, pin: String, item: Item
    ) {
        var sock: Socket? = null
        var bt: android.bluetooth.BluetoothSocket? = null
        var inStream: InputStream? = null
        var outStream: OutputStream? = null
        val cancelFlag = cancels[item.id]
        try {
            when (target) {
                is FileTarget.Lan -> {
                    val s = Socket()
                    s.connect(InetSocketAddress(target.host, target.port), 5000)
                    s.soTimeout = 20000
                    sock = s
                    inStream = s.getInputStream()
                    outStream = s.getOutputStream()
                }
                is FileTarget.Bt -> {
                    val s = target.device.createRfcommSocketToServiceRecord(UUID.fromString(RemoteFileProtocol.BT_FILE_UUID))
                    s.connect()
                    bt = s
                    inStream = s.inputStream
                    outStream = s.outputStream
                }
            }
            sockets[item.id] = { runCatching { sock?.close() }; runCatching { bt?.close() } }
            val reader = inStream!!.bufferedReader(Charsets.UTF_8)
            val writer = outStream!!.bufferedWriter(Charsets.UTF_8)
            val sha = FileInputStream(file).use { RemoteFileProtocol.sha256Of(it) }
            if (cancelFlag?.get() == true) throw IOException("CANCELLED")
            writer.write(RemoteFileProtocol.handshake(pin, size, name, mime, sha) + "\n")
            writer.flush()
            val ack = reader.readLine()?.trim() ?: "ERR NO_REPLY"
            if (ack != "OK") {
                item.status = Status.CANCELLED.takeIf { cancelFlag?.get() == true } ?: Status.ERROR
                item.error = RemoteProtocol.errCode(ack).ifBlank { ack }
                return
            }
            item.status = Status.TRANSFERRING
            emit(item)
            FileInputStream(file).use { inp ->
                RemoteFileIo.sendBody(inp, outStream!!, size, { cancelFlag?.get() == true }) { sent ->
                    item.transferred = sent
                    emit(item)
                }
            }
            sock?.soTimeout = 30000
            val done = reader.readLine()?.trim() ?: "ERR NO_REPLY"
            if (done.startsWith("OK DONE")) {
                item.transferred = size
                item.status = Status.DONE
                item.error = ""
            } else {
                item.status = Status.CANCELLED.takeIf { cancelFlag?.get() == true } ?: Status.ERROR
                item.error = RemoteProtocol.errCode(done).ifBlank { done }
            }
        } catch (e: Exception) {
            item.status = Status.CANCELLED.takeIf { cancelFlag?.get() == true } ?: Status.ERROR
            item.error = if (cancelFlag?.get() == true) RemoteFileProtocol.ERR_CANCELLED else RemoteFileProtocol.ERR_IO
        } finally {
            runCatching { outStream?.close() }
            runCatching { inStream?.close() }
            runCatching { sock?.close() }
            runCatching { bt?.close() }
            finishItem(item)
        }
    }

    /** 文件服务收到一个连接：校验握手、落盘、校验 SHA-256，全程有回执。 */
    fun handleIncoming(context: Context, input: InputStream, output: OutputStream, closer: () -> Unit) {
        var target: SavedFile? = null
        var out: OutputStream? = null
        var item: Item? = null
        try {
            val reader = input.bufferedReader(Charsets.UTF_8)
            val writer = output.bufferedWriter(Charsets.UTF_8)
            val line = reader.readLine() ?: return
            val h = RemoteFileProtocol.parseHandshake(line)
            val pin = runCatching { pinProvider?.invoke() }.getOrNull().orEmpty()
            val err = if (h == null) RemoteFileProtocol.ERR_FORMAT else RemoteFileProtocol.validate(h, pin)
            if (err != null) {
                writer.write("ERR $err\n"); writer.flush()
                return
            }
            writer.write("OK\n"); writer.flush()
            val hs = h!!
            val peer = runCatching { selfName?.invoke() }.getOrNull() ?: "朝夕设备"
            item = Item(name = hs.name, mime = hs.mime, size = hs.size, direction = Direction.RECEIVE, peerName = peer, status = Status.TRANSFERRING)
            val cancelFlag = AtomicBoolean(false)
            cancels[item.id] = cancelFlag
            sockets[item.id] = closer
            emit(item)

            val opened = RemoteFileStore.openTarget(context, hs.name, hs.mime)
            if (opened == null) {
                writer.write("ERR ${RemoteFileProtocol.ERR_STORAGE}\n"); writer.flush()
                item.status = Status.ERROR
                item.error = RemoteFileProtocol.ERR_STORAGE
                return
            }
            out = opened.first
            target = opened.second
            val (got, sha) = RemoteFileIo.receiveBody(input, out, hs.size, { cancelFlag.get() }) { n ->
                item.transferred = n
                emit(item)
            }
            runCatching { out.close() }
            out = null
            val ok = got == hs.size && (hs.sha256.isEmpty() || hs.sha256 == sha)
            if (cancelFlag.get()) {
                RemoteFileStore.finish(context, target, false)
                writer.write("ERR ${RemoteFileProtocol.ERR_CANCELLED}\n"); writer.flush()
                item.status = Status.CANCELLED
                item.error = RemoteFileProtocol.ERR_CANCELLED
            } else if (!ok) {
                RemoteFileStore.finish(context, target, false)
                writer.write("ERR ${RemoteFileProtocol.ERR_HASH}\n"); writer.flush()
                item.status = Status.ERROR
                item.error = RemoteFileProtocol.ERR_HASH
            } else {
                RemoteFileStore.finish(context, target, true)
                item.saved = target
                item.transferred = got
                item.status = Status.DONE
                writer.write("OK DONE|$sha\n"); writer.flush()
                runCatching { onIncomingFile?.invoke(item) }
            }
        } catch (e: Exception) {
            if (out != null) runCatching { out.close() }
            if (target != null) RemoteFileStore.finish(context, target, false)
            item?.let { cur ->
                val wasCancelled = cancels[cur.id]?.get() == true
                cur.status = if (wasCancelled) Status.CANCELLED else Status.ERROR
                cur.error = if (wasCancelled) RemoteFileProtocol.ERR_CANCELLED else RemoteFileProtocol.ERR_IO
            }
            runCatching { output.write("ERR ${RemoteFileProtocol.ERR_IO}\n".toByteArray(Charsets.UTF_8)); output.flush() }
        } finally {
            if (out != null) runCatching { out.close() }
            if (item != null) {
                cancels.remove(item.id)
                sockets.remove(item.id)
                emit(item)
            }
            runCatching { closer() }
        }
    }
}
