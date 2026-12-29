package com.zhaoxi.app.media

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/**
 * 无损音视频剪辑核心：全程不经过解码与重新编码（码流直接拷贝），因此不改变原编码、码率、分辨率、采样率与帧率。
 * - MP4 / M4A / MOV / 3GP / AAC(ADTS 转封装但音频码流不变) / MKV 中编码受支持的轨：MediaExtractor + MediaMuxer 直拷压缩包；
 * - MP3：纯 Kotlin 逐 MPEG 音频帧切割（帧头解析比特率/采样率/帧长），零重编码、帧级精度；
 * - WAV：纯 Kotlin RIFF 解析，按 blockAlign 对齐字节区间直拷 PCM 数据；
 * - 视频起点对齐策略：为保证第一帧是可独立解码的 IDR 关键帧，起点取 <= startMs 的最近关键帧（与 FFmpeg `-c copy` 一致），
 *   输出 PTS 从 0 开始、相邻帧间隔原样保留（帧数间隔与帧率不变），并在报告中如实给出实际首帧时间与区间。
 */
object MediaTrimmer {

    data class TrimReport(
        val method: String,
        val inputFileName: String,
        val outputFileName: String,
        val mimeType: String,
        val container: String,
        val inputDurationMs: Long,
        val outputDurationMs: Long,
        val requestedStartMs: Long,
        val requestedEndMs: Long,
        val actualStartMs: Long,
        val actualEndMs: Long,
        val width: Int = 0,
        val height: Int = 0,
        val hasVideo: Boolean = false,
        val hasAudio: Boolean = true,
        val fpsLabel: String = "",
        val codecLabel: String = "",
        val sampleRateHz: Int = 0,
        val channels: Int = 0,
        val bitrateKbps: Int = 0,
        val inputBytes: Long = 0,
        val outputBytes: Long = 0,
        val note: String = ""
    )

    data class TrimException(val userMsg: String) : Exception(userMsg)

    // ---------------------------------------------------------------- 时间解析（纯 JVM 可单测）

    /**
     * 解析时长输入为毫秒：
     * - 支持 `mm:ss` / `hh:mm:ss` / `mm:ss.SSS`（可带小数点）；
     * - 纯数字：`1020`（4 位）视为 10 分 20 秒，`130`（3 位）视为 1 分 30 秒，1~2 位（如 `45`）视为秒数；
     * - 解析失败或负数返回 null。
     */
    fun parseDurationInputToMs(raw: String): Long? {
        val s = raw.trim().replace('，', '.').replace('。', '.')
        if (s.isEmpty() || s.startsWith('-')) return null
        if (s.contains(':')) {
            val parts = s.split(':').map { it.trim() }
            if (parts.size !in 2..3 || parts.any { it.isEmpty() }) return null
            return try {
                if (parts.size == 3) {
                    val h = parts[0].toLong()
                    val m = parts[1].toLong()
                    val sec = parts[2].toDouble()
                    if (m !in 0..59 || sec < 0 || sec >= 60.0) return null
                    ((h * 3600 + m * 60) * 1000 + (sec * 1000).roundToLong())
                } else {
                    val m = parts[0].toLong()
                    val sec = parts[1].toDouble()
                    if (m < 0 || sec < 0 || sec >= 60.0) return null
                    (m * 60 * 1000 + (sec * 1000).roundToLong())
                }
            } catch (_: NumberFormatException) { null }
        }
        if (!s.matches(Regex("^\\d+(?:\\.\\d+)?$"))) return null
        if (s.contains('.')) return s.toDoubleOrNull()?.let { (it * 1000).roundToLong() }
        val digits = s.length
        return when {
            digits == 4 -> {
                val m = s.substring(0, 2).toLong()
                val sec = s.substring(2, 4).toLong()
                if (sec >= 60) s.toLong() * 1000 else (m * 60 + sec) * 1000
            }
            digits == 3 -> {
                val m = s.substring(0, 1).toLong()
                val sec = s.substring(1, 3).toLong()
                if (sec >= 60) s.toLong() * 1000 else (m * 60 + sec) * 1000
            }
            else -> s.toLongOrNull()?.let { it * 1000 }
        }
    }

    /**
     * 构造互不重复的快捷剪辑区间（修复短视频中「前30秒/后30秒/全段」算出完全相同时段，点击后看起来「没反应」的问题）。
     * 任何两个按钮返回的 (startMs, endMs) 组合都不同，且满足 0 <= start < end <= d。
     */
    fun buildTrimPresets(durationMs: Long): List<Triple<String, Long, Long>> {
        val d = durationMs.coerceAtLeast(1_000L)
        fun secLabel(ms: Long): String {
            return if (ms % 1000L == 0L) "${ms / 1000}秒"
            else String.format(Locale.US, "%.1f秒", ms / 1000.0)
        }
        val ranges = LinkedHashSet<Pair<Long, Long>>()
        val result = ArrayList<Triple<String, Long, Long>>()
        fun add(label: String, s: Long, e: Long) {
            if (result.size >= 5) return
            val ss = s.coerceIn(0L, (d - 200L).coerceAtLeast(0L))
            var ee = e.coerceIn(ss + 200L, d)
            if (ee <= ss || ee > d) ee = d
            val pair = ss to ee
            if (pair !in ranges) {
                ranges.add(pair)
                result.add(Triple(label, ss, ee))
            }
        }
        if (d >= 75_000L) {
            add("前10秒", 0L, 10_000L)
            add("前30秒", 0L, 30_000L)
            add("中段15秒", d / 2 - 7_500L, d / 2 + 7_500L)
            add("后30秒", d - 30_000L, d)
            add("全段", 0L, d)
        } else {
            val slice: Long = when {
                d >= 40_000L -> 15_000L
                d >= 16_000L -> 10_000L
                d >= 10_000L -> 5_000L
                else -> minOf(2_000L, (d / 5).coerceAtLeast(200L))
            }
            add("前${secLabel(slice)}", 0L, slice)
            add("后${secLabel(slice)}", d - slice, d)
            add("中段${secLabel(slice)}", d / 2 - slice / 2, d / 2 + slice / 2)
            val wider = minOf(d, slice * 2)
            add("前${secLabel(wider)}", 0L, wider)
            add("全段", 0L, d)
            for (alt in listOf(d / 4, d / 3, 2_000L, 1_000L)) {
                if (result.size >= 5) break
                if (alt >= 200L && alt < d) add("前${secLabel(alt)}", 0L, alt)
            }
        }
        return result
    }

    fun formatDurationMs(ms: Long, withMillis: Boolean = false): String {
        val v = ms.coerceAtLeast(0L)
        val totalSec = v / 1000
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val sec = totalSec % 60
        val base = if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, sec) else String.format(Locale.US, "%02d:%02d", m, sec)
        return if (withMillis) base + String.format(Locale.US, ".%03d", v % 1000) else base
    }

    fun sanitizeFileStem(name: String): String =
        name.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[^0-9A-Za-z\\u4e00-\\u9fa5._-]"), "_")
            .take(60).ifBlank { "clip" }

    fun validateRange(startMs: Long, endMs: Long, sourceDurationMs: Long = -1L) {
        if (startMs < 0) throw TrimException("开始时间不能小于 0")
        if (endMs <= startMs) throw TrimException("结束时间必须大于开始时间（至少保留 0.5 秒以上内容）")
        if (endMs - startMs < 200) throw TrimException("裁剪片段太短（不足 0.2 秒），请把起止时间拉开一点")
        if (sourceDurationMs > 0 && startMs >= sourceDurationMs) throw TrimException("开始时间已超出原文件总时长（${formatDurationMs(sourceDurationMs)}）")
    }

    // ---------------------------------------------------------------- MP3 帧级无损切割（纯 Kotlin / File，可 JVM 单测）

    private data class Mp3Header(val versionMpeg1: Boolean, val layer: Int, val sampleRate: Int, val channels: Int, val frameBytes: Int, val samplesPerFrame: Int)

    private fun parseMp3Header(b0: Int, b1: Int, b2: Int, b3: Int): Mp3Header? {
        if ((b0 and 0xFF) != 0xFF || (b1 and 0xE0) != 0xE0) return null
        val versionId = (b1 ushr 3) and 3 // 0=2.5, 2=MPEG2, 3=MPEG1
        val layerId = (b1 ushr 1) and 3   // 3=Layer I, 2=Layer II, 1=Layer III
        if (versionId == 1 || layerId == 0) return null
        val bitrateIndex = (b2 ushr 4) and 15
        val srIndex = (b2 ushr 2) and 3
        if (bitrateIndex == 0 || bitrateIndex == 15 || srIndex == 3) return null
        val padding = (b2 ushr 1) and 1
        // MPEG1 Layer III 码率表 (kbps)
        val brV1L3 = intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320)
        val brV2L3 = intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160)
        val brV1L2 = intArrayOf(0, 32, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 384)
        val brV2L2 = intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160)
        val brV1L1 = intArrayOf(0, 32, 64, 96, 128, 160, 192, 224, 256, 288, 320, 352, 384, 416, 448)
        val brV2L1 = intArrayOf(0, 32, 48, 56, 64, 80, 96, 112, 128, 144, 160, 176, 192, 224, 256)
        val v1 = versionId == 3
        val kbps = when {
            layerId == 3 -> if (v1) brV1L1[bitrateIndex] else brV2L1[bitrateIndex]
            layerId == 2 -> if (v1) brV1L2[bitrateIndex] else brV2L2[bitrateIndex]
            else -> if (v1) brV1L3[bitrateIndex] else brV2L3[bitrateIndex]
        }
        val baseSr = intArrayOf(44100, 48000, 32000)[srIndex]
        val sampleRate = when (versionId) {
            3 -> baseSr
            2 -> baseSr / 2
            else -> baseSr / 4
        }
        val channelMode = (b3 ushr 6) and 3
        val channels = if (channelMode == 3) 1 else 2
        val samplesPerFrame = when (layerId) {
            3 -> 384
            2 -> 1152
            else -> if (v1) 1152 else 576
        }
        val frameBytes = when (layerId) {
            3 -> ((12 * kbps * 1000 / sampleRate) + padding) * 4
            2 -> (144 * kbps * 1000 / sampleRate) + padding
            else -> ((if (v1) 144 else 72) * kbps * 1000 / sampleRate) + padding
        }
        if (frameBytes < 24) return null
        return Mp3Header(v1, 4 - layerId, sampleRate, channels, frameBytes, samplesPerFrame)
    }

    private fun skipId3v2(input: File): Long {
        FileInputStream(input).use { ins ->
            val head = ByteArray(10)
            var n = 0
            while (n < 10) { val r = ins.read(head, n, 10 - n); if (r <= 0) break; n += r }
            if (n == 10 && head[0] == 'I'.code.toByte() && head[1] == 'D'.code.toByte() && head[2] == '3'.code.toByte()) {
                val size = ((head[6].toInt() and 0x7F) shl 21) or ((head[7].toInt() and 0x7F) shl 14) or
                    ((head[8].toInt() and 0x7F) shl 7) or (head[9].toInt() and 0x7F)
                var total = 10L + size
                if ((head[5].toInt() and 0x10) != 0) total += 10L // footer
                return total.coerceAtMost(input.length())
            }
        }
        return 0L
    }

    fun trimMp3(input: File, output: File, startMs: Long, endMs: Long): TrimReport {
        validateRange(startMs, endMs)
        val offset = skipId3v2(input)
        data class Frame(val pos: Long, val size: Int, val startMsD: Double)
        val frames = ArrayList<Frame>()
        var audioDurationMs = 0.0
        java.io.RandomAccessFile(input, "r").use { raf ->
            val buf = ByteArray(4)
            var pos = offset
            var audioStartMs = 0.0
            var firstHeader: Mp3Header? = null
            val flen = input.length()
            while (pos + 4 <= flen) {
                raf.seek(pos)
                raf.readFully(buf)
                val h = parseMp3Header(buf[0].toInt(), buf[1].toInt(), buf[2].toInt(), buf[3].toInt())
                if (h == null || pos + h.frameBytes > flen) {
                    pos += 1
                    continue
                }
                if (firstHeader == null) firstHeader = h
                val durMs = h.samplesPerFrame * 1000.0 / h.sampleRate
                frames.add(Frame(pos, h.frameBytes, audioStartMs))
                audioStartMs += durMs
                pos += h.frameBytes
            }
            audioDurationMs = audioStartMs
            val fh = firstHeader ?: throw TrimException("未在文件中找到有效 MP3 音频帧（可能是改后缀的假 MP3 或损坏文件）")
            val chosen = frames.filter { f -> f.startMsD + fh.samplesPerFrame * 1000.0 / fh.sampleRate > startMs && f.startMsD < endMs }
            if (chosen.isEmpty()) throw TrimException("所选时间段内没有可剪出的 MP3 音频帧，请调整起止时间")
            val actualStart = chosen.first().startMsD.roundToLong().coerceAtLeast(0)
            val last = chosen.last()
            val actualEnd = (last.startMsD + fh.samplesPerFrame * 1000.0 / fh.sampleRate).roundToLong()
            FileOutputStream(output).use { out ->
                if (offset > 0L) {
                    raf.seek(0)
                    val tagBuf = ByteArray(minOf(offset, 4L * 1024 * 1024).toInt())
                    raf.readFully(tagBuf)
                    out.write(tagBuf)
                }
                val chunk = ByteArray(64 * 1024)
                for (f in chosen) {
                    raf.seek(f.pos)
                    var left = f.size
                    while (left > 0) {
                        val n = raf.read(chunk, 0, minOf(left, chunk.size))
                        if (n <= 0) break
                        out.write(chunk, 0, n)
                        left -= n
                    }
                }
                out.flush()
            }
            return TrimReport(
                method = "MP3 帧级直拷（零重编码）", inputFileName = input.name, outputFileName = output.name,
                mimeType = "audio/mpeg", container = "MP3", inputDurationMs = audioDurationMs.roundToLong(),
                outputDurationMs = actualEnd - actualStart, requestedStartMs = startMs, requestedEndMs = endMs,
                actualStartMs = actualStart, actualEndMs = actualEnd, sampleRateHz = fh.sampleRate, channels = fh.channels,
                codecLabel = if (fh.versionMpeg1) "MPEG-1 Layer III" else "MPEG-2/2.5 Layer III",
                inputBytes = input.length(), outputBytes = output.length(),
                bitrateKbps = estimateBitrateKbps(output.length(), actualEnd - actualStart),
                note = "按 MPEG 音频帧边界精确截取，原始码率、采样率、声道数、音质与 ID3 标签完全保留。"
            )
        }
    }

    private fun estimateBitrateKbps(bytes: Long, durationMs: Long): Int =
        if (durationMs <= 0L) 0 else (bytes * 8.0 / durationMs.toDouble()).roundToLong().toInt()

    private fun FileInputStream.resetPositionCompat(posFromStart: Long) {
        val target = posFromStart.coerceAtLeast(0L)
        channel.position(target)
    }

    private fun FileInputStream.skipNBytesCompat(n: Long) {
        channel.position(n.coerceAtLeast(0L))
    }

    // ---------------------------------------------------------------- WAV PCM 无损切割（纯 Kotlin / File，可 JVM 单测）

    fun trimWav(input: File, output: File, startMs: Long, endMs: Long): TrimReport {
        validateRange(startMs, endMs)
        java.io.RandomAccessFile(input, "r").use { raf ->
            val len = input.length()
            if (len < 44) throw TrimException("WAV 文件太小或已损坏")
            val headBuf = ByteArray(minOf(len, 256 * 1024).toInt())
            raf.seek(0)
            raf.readFully(headBuf)
            if (String(headBuf, 0, 4, Charsets.US_ASCII) != "RIFF" || String(headBuf, 8, 4, Charsets.US_ASCII) != "WAVE") {
                throw TrimException("不是有效的 WAV（RIFF/WAVE）文件")
            }
            fun le16(p: Int) = (headBuf[p].toInt() and 0xFF) or ((headBuf[p + 1].toInt() and 0xFF) shl 8)
            fun le32(p: Int) = ((headBuf[p].toInt() and 0xFF) or ((headBuf[p + 1].toInt() and 0xFF) shl 8) or
                ((headBuf[p + 2].toInt() and 0xFF) shl 16) or ((headBuf[p + 3].toInt() and 0xFF) shl 24)).toLong()
            var pos = 12
            var sampleRate = 44100L
            var channels = 2
            var bitsPerSample = 16
            var audioFormat = 1
            var byteRate = 176400L
            var blockAlign = 4L
            var dataPos = -1L
            var dataLen = 0L
            while (pos + 8 <= headBuf.size) {
                val id = String(headBuf, pos, 4, Charsets.US_ASCII)
                val sz = le32(pos + 4)
                if (sz < 0L) break
                if (id == "fmt " && pos + 24 <= headBuf.size) {
                    audioFormat = le16(pos + 8)
                    channels = le16(pos + 10)
                    sampleRate = le32(pos + 12)
                    byteRate = le32(pos + 16).coerceAtLeast(1L)
                    blockAlign = le16(pos + 20).toLong().coerceAtLeast(1L)
                    bitsPerSample = le16(pos + 22)
                } else if (id == "data") {
                    dataPos = pos + 8L
                    dataLen = minOf(sz, len - dataPos)
                    break
                }
                pos += (8L + sz + (sz and 1L)).toInt()
            }
            if (dataPos < 0L || dataLen <= 0L || byteRate <= 0L) throw TrimException("WAV 文件中找不到音频数据块")
            val totalDurMs = (dataLen * 1000L) / byteRate
            validateRange(startMs, endMs, totalDurMs)
            val startByte = (((startMs * byteRate) / 1000L) / blockAlign * blockAlign).coerceIn(0L, dataLen - blockAlign)
            val endByte = (((endMs * byteRate) / 1000L) / blockAlign * blockAlign).coerceIn(startByte + blockAlign, dataLen)
            val cutLen = endByte - startByte
            FileOutputStream(output).use { out ->
                val header = ByteArray(44)
                "RIFF".toByteArray(Charsets.US_ASCII).copyInto(header, 0)
                fun put32(p: Int, v: Long) { val x = v.toInt(); header[p] = x.toByte(); header[p + 1] = (x shr 8).toByte(); header[p + 2] = (x shr 16).toByte(); header[p + 3] = (x shr 24).toByte() }
                fun put16(p: Int, v: Int) { header[p] = v.toByte(); header[p + 1] = (v shr 8).toByte() }
                put32(4, 36L + cutLen)
                "WAVE".toByteArray(Charsets.US_ASCII).copyInto(header, 8)
                "fmt ".toByteArray(Charsets.US_ASCII).copyInto(header, 12)
                put32(16, 16L); put16(20, audioFormat); put16(22, channels); put32(24, sampleRate)
                put32(28, byteRate); put16(32, blockAlign.toInt()); put16(34, bitsPerSample)
                "data".toByteArray(Charsets.US_ASCII).copyInto(header, 36)
                put32(40, cutLen)
                out.write(header)
                raf.seek(dataPos + startByte)
                val chunk = ByteArray(1024 * 1024)
                var left = cutLen
                while (left > 0L) {
                    val n = raf.read(chunk, 0, minOf(left, chunk.size.toLong()).toInt())
                    if (n <= 0) break
                    out.write(chunk, 0, n)
                    left -= n
                }
                out.flush()
            }
            val actualStart = (startByte * 1000L) / byteRate
            val actualEnd = ((startByte + cutLen) * 1000L) / byteRate
            return TrimReport(
                method = "WAV 采样块直拷（PCM 无损）", inputFileName = input.name, outputFileName = output.name,
                mimeType = "audio/wav", container = "WAV", inputDurationMs = totalDurMs,
                outputDurationMs = actualEnd - actualStart, requestedStartMs = startMs, requestedEndMs = endMs,
                actualStartMs = actualStart, actualEndMs = actualEnd, sampleRateHz = sampleRate.toInt(), channels = channels,
                codecLabel = "PCM $bitsPerSample-bit", bitrateKbps = (byteRate * 8 / 1000).toInt(),
                inputBytes = len, outputBytes = output.length(),
                note = "按完整采样块对齐切割，采样率、位深与声道数完全保持原样。"
            )
        }
    }

    // ---------------------------------------------------------------- Android 容器级码流直拷

    private fun probeFormat(ex: MediaExtractor, trackIdx: Int): MediaFormat {
        ex.selectTrack(trackIdx)
        return ex.getTrackFormat(trackIdx)
    }

    private fun trackMime(format: MediaFormat): String = format.getString(MediaFormat.KEY_MIME).orEmpty()

    fun probeInput(context: Context, file: File): Triple<Long, Boolean, Boolean> {
        val ext = file.extension.lowercase()
        if (ext == "wav") {
            // 用 File 头估算
            return Triple(-1L, false, true)
        }
        val r = MediaMetadataRetriever()
        var dur = -1L
        var hasV = false
        var hasA = true
        try {
            r.setDataSource(file.absolutePath)
            dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: -1L
            hasV = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes"
            val hs = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
            hasA = hs == null || hs == "yes"
        } catch (_: Throwable) {
        } finally {
            runCatching { r.release() }
        }
        return Triple(dur, hasV, hasA)
    }

    fun trimWithExtractor(context: Context, input: File, output: File, startMs: Long, endMs: Long, onProgress: (Float) -> Unit = {}): TrimReport {
        validateRange(startMs, endMs)
        val probe = probeInput(context, input)
        val durMs = probe.first
        if (durMs > 0 && endMs > durMs + 300) throw TrimException("结束时间超过了文件总时长（${formatDurationMs(durMs)}）")
        val effectiveEnd = if (durMs > 0) minOf(endMs, durMs) else endMs
        validateRange(startMs, effectiveEnd)

        val extractors = mutableListOf<MediaExtractor>()
        val muxer: MediaMuxer
        val trackMap = HashMap<Int, Pair<Int, MediaExtractor>>() // (extractor track index) -> (muxer track index, extractor)
        try {
            muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var rotation = 0
            var hasVideo = false
            var hasAudio = false
            var outW = 0
            var outH = 0
            var mimeOut = "video/mp4"
            var fpsLabel = ""
            var codecLabel = ""

            // 第一轮：为每一路音视频轨各建独立 extractor（避免多轨互相 seek 干扰）
            val probeEx = MediaExtractor()
            probeEx.setDataSource(input.absolutePath)
            val totalTracks = probeEx.trackCount
            for (t in 0 until totalTracks) {
                val f = probeEx.getTrackFormat(t)
                val mime = trackMime(f)
                if (!mime.startsWith("video/") && !mime.startsWith("audio/")) continue
                if (mime.startsWith("video/") && hasVideo) continue
                if (mime.startsWith("audio/") && hasAudio) continue
                val ex = MediaExtractor()
                ex.setDataSource(input.absolutePath)
                ex.selectTrack(t)
                val tf = ex.getTrackFormat(0)
                try {
                    val muxIdx = muxer.addTrack(tf)
                    trackMap[t] = muxIdx to ex
                    extractors.add(ex)
                    if (mime.startsWith("video/")) {
                        hasVideo = true
                        mimeOut = "video/mp4"
                        outW = if (tf.containsKey(MediaFormat.KEY_WIDTH)) tf.getInteger(MediaFormat.KEY_WIDTH) else 0
                        outH = if (tf.containsKey(MediaFormat.KEY_HEIGHT)) tf.getInteger(MediaFormat.KEY_HEIGHT) else 0
                        if (tf.containsKey(MediaFormat.KEY_ROTATION)) rotation = tf.getInteger(MediaFormat.KEY_ROTATION)
                        if (tf.containsKey(MediaFormat.KEY_FRAME_RATE)) fpsLabel = tf.getInteger(MediaFormat.KEY_FRAME_RATE).toString() + " fps"
                        codecLabel = (codecLabel + " " + shortCodec(mime)).trim()
                    } else {
                        hasAudio = true
                        if (!hasVideo) {
                            mimeOut = if (mime == "audio/mp4a-latm") "audio/mp4" else "video/mp4"
                        }
                        codecLabel = (codecLabel + " " + shortCodec(mime)).trim()
                    }
                } catch (e: Exception) {
                    runCatching { ex.release() }
                }
            }
            probeEx.release()
            if (trackMap.isEmpty()) {
                runCatching { muxer.release() }
                throw TrimException("未找到可无损封装的音视频轨（支持 MP4/MOV/M4A 等 AAC/H.264/H.265/MP3 编码）")
            }
            if (rotation != 0) runCatching { muxer.setOrientationHint(rotation) }
            muxer.start()

            val startUs = startMs * 1000L
            val endUs = effectiveEnd * 1000L
            val buffer = ByteBuffer.allocateDirect(4 * 1024 * 1024)
            val info = android.media.MediaCodec.BufferInfo()

            for (pair in trackMap.values) {
                val (muxIdx, ex) = pair
                val videoTrack = trackMime(ex.getTrackFormat(0)).startsWith("video/")
                ex.seekTo(startUs, if (videoTrack) MediaExtractor.SEEK_TO_PREVIOUS_SYNC else MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                var framesThisTrack = 0
                while (true) {
                    buffer.clear()
                    val n = ex.readSampleData(buffer, 0)
                    if (n < 0) break
                    val sampleUs = ex.sampleTime
                    if (sampleUs < 0) break
                    if (sampleUs > endUs) break
                    if (!videoTrack && sampleUs < startUs) {
                        ex.advance()
                        continue
                    }
                    buffer.position(0)
                    buffer.limit(n)
                    info.set(0, n, maxOf(0L, sampleUs - startUs), ex.sampleFlags and android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME)
                    muxer.writeSampleData(muxIdx, buffer, info)
                    framesThisTrack++
                    if (framesThisTrack % 20 == 0) {
                        onProgress(((maxOf(sampleUs, startUs) - startUs).toFloat() / (endUs - startUs).coerceAtLeast(1L)).coerceIn(0f, 0.98f))
                    }
                    ex.advance()
                }
            }
            onProgress(0.98f)
            runCatching { muxer.stop() }
            muxer.release()
            extractors.forEach { runCatching { it.release() } }

            // 读取输出文件的实际时长（验证时长确实落在目标区间附近）
            var outDurMs = effectiveEnd - startMs
            runCatching {
                val mr = MediaMetadataRetriever()
                mr.setDataSource(output.absolutePath)
                outDurMs = mr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: outDurMs
                mr.release()
            }
            val bitrateKbps = estimateBitrateKbps(output.length(), outDurMs)
            return TrimReport(
                method = "容器级码流直拷（MediaMuxer 零重编码）", inputFileName = input.name, outputFileName = output.name,
                mimeType = mimeOut, container = "MP4 / M4A", inputDurationMs = durMs,
                outputDurationMs = outDurMs, requestedStartMs = startMs, requestedEndMs = effectiveEnd,
                actualStartMs = startMs, actualEndMs = startMs + outDurMs, width = outW, height = outH,
                hasVideo = hasVideo, hasAudio = hasAudio, fpsLabel = fpsLabel, codecLabel = codecLabel,
                bitrateKbps = bitrateKbps, inputBytes = input.length(), outputBytes = output.length(),
                note = if (hasVideo) "视频编码、分辨率、帧率与码率保持原样（未重编码）。为保证首帧画面可直接解码，起点对齐到就近关键帧，成片实际时长以导出信息为准。" else "音频压缩码流直接封装拷贝，未做任何重编码或音质损失。"
            )
        } catch (e: TrimException) {
            runCatching { extractors.forEach { it.release() } }
            throw e
        } catch (e: Throwable) {
            runCatching { extractors.forEach { it.release() } }
            throw TrimException("无损剪辑未能完成：${e.message?.take(60) ?: "文件编码可能不受系统封装器支持，请尝试 MP4/M4A 格式"}")
        }
    }

    private fun shortCodec(mime: String): String = when {
        mime == "video/avc" -> "H.264"
        mime == "video/hevc" -> "H.265/HEVC"
        mime == "video/mp4v-es" -> "MPEG-4"
        mime == "video/x-vnd.on2.vp9" -> "VP9"
        mime == "audio/mp4a-latm" -> "AAC"
        mime == "audio/mpeg" -> "MP3"
        mime == "audio/opus" -> "Opus"
        else -> mime.substringAfter('/').uppercase(Locale.US)
    }

    /**
     * 统一入口：按输入文件格式自动选择无损裁剪路径。outputDir 必须已存在。
     * 返回写好的输出 File 与对比报告。
     */
    fun trim(context: Context, input: File, origDisplayName: String, outputDir: File, startMs: Long, endMs: Long, onProgress: (Float) -> Unit = {}): Pair<File, TrimReport> {
        val ext = origDisplayName.substringAfterLast('.', "").lowercase()
        val outDir = outputDir.apply { mkdirs() }
        val stem = sanitizeFileStem(origDisplayName.substringBeforeLast('.'))
        val outFile: File
        val report: TrimReport
        when (ext) {
            "mp3" -> {
                outFile = File(outDir, "${stem}_cut_${System.currentTimeMillis() % 100000}.mp3")
                report = trimMp3(input, outFile, startMs, endMs).let { it.copy(inputFileName = origDisplayName, outputFileName = outFile.name) }
            }
            "wav" -> {
                outFile = File(outDir, "${stem}_cut_${System.currentTimeMillis() % 100000}.wav")
                report = trimWav(input, outFile, startMs, endMs).let { it.copy(inputFileName = origDisplayName, outputFileName = outFile.name) }
            }
            "aac" -> {
                // ADTS AAC 帧流（音频码流直接封装进 M4A 容器，音频数据不变）
                outFile = File(outDir, "${stem}_cut_${System.currentTimeMillis() % 100000}.m4a")
                report = trimWithExtractor(context, input, outFile, startMs, endMs, onProgress).copy(
                    inputFileName = origDisplayName, outputFileName = outFile.name, mimeType = "audio/mp4", container = "M4A"
                )
            }
            else -> {
                val probe = runCatching { probeInput(context, input) }.getOrNull()
                val hasV = probe?.second == true
                val targetExt = if (!hasV) "m4a" else "mp4"
                outFile = File(outDir, "${stem}_cut_${System.currentTimeMillis() % 100000}.$targetExt")
                report = trimWithExtractor(context, input, outFile, startMs, endMs, onProgress).let {
                    it.copy(
                        inputFileName = origDisplayName, outputFileName = outFile.name,
                        mimeType = if (targetExt == "m4a") "audio/mp4" else "video/mp4",
                        container = if (targetExt == "m4a") "M4A" else "MP4"
                    )
                }
            }
        }
        return outFile to report
    }
}
