package com.zhaoxi.app.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

data class ExportResult(
    val success: Boolean,
    val fileName: String,
    val locationText: String,
    val message: String,
    /** 可分享的文件（私有目录副本），失败时为空。 */
    val shareUri: Uri? = null,
    val bytes: Int = 0
)

data class ImportResult(
    val success: Boolean,
    val data: AppData?,
    val message: String
)

/** 一键导出：把事项、签到、习惯与偏好写成 JSON，保存到系统「下载」目录，并留一份可分享副本。 */
object DataExporter {
    private const val APP_VERSION = "1.1.0"

    fun buildBackupJson(data: AppData, now: LocalDateTime = LocalDateTime.now()): String {
        val root = JSONObject()
        root.put("schema", 1)
        root.put("app", "朝夕 Zhaoxi")
        root.put("version", APP_VERSION)
        root.put("exportedAt", now.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME))
        root.put("data", JSONObject(TaskStore.encode(data)))
        return root.toString(2)
    }

    fun export(context: Context, data: AppData, now: LocalDateTime = LocalDateTime.now()): ExportResult {
        val fileName = "朝夕备份-${now.format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))}.json"
        val json = buildBackupJson(data, now)
        val bytes = json.toByteArray(Charsets.UTF_8)
        // 私有目录副本：用于「分享到微信 / 文件管理器」，不依赖存储权限
        val shareUri = runCatching { writeCacheCopy(context, fileName, bytes) }.getOrNull()

        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/朝夕备份")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("无法在下载目录创建文件")
                resolver.openOutputStream(uri)?.use { out -> out.write(bytes) }
                    ?: error("无法写入导出文件")
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
                ExportResult(true, fileName, "下载/朝夕备份/$fileName", "已导出到「下载/朝夕备份」", shareUri, bytes.size)
            } else {
                val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "朝夕备份").apply { mkdirs() }
                val file = File(dir, fileName)
                file.writeBytes(bytes)
                ExportResult(true, fileName, file.absolutePath, "已导出到应用专属目录", shareUri, bytes.size)
            }
        }.getOrElse { e ->
            ExportResult(false, fileName, "", "导出失败：${e.message ?: "未知错误"}", shareUri, bytes.size)
        }
    }

    private fun writeCacheCopy(context: Context, fileName: String, bytes: ByteArray): Uri {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeBytes(bytes)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    /** 调起系统分享，把备份文件发给微信 / 邮件 / 文件管理器。 */
    fun shareIntent(uri: Uri): Intent {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, "把备份发到").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    // ---------------------------------------------------------------- v2.5：导出到手机日历 (.ics)

    private fun icsEsc(s: String): String = s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,")
        .replace("\n", "\\n").replace("\r", "")

    /** 生成标准 iCalendar 文本：全天事项用 DATE，有钟点的用 Asia/Shanghai 本地时间，提前 30 分钟提醒。 */
    fun buildIcs(data: AppData, now: LocalDateTime = LocalDateTime.now()): String {
        val stamp = now.format(DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss"))
        val sb = StringBuilder()
        sb.append("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//Zhaoxi//Zhaoxi Schedule//CN\r\nCALSCALE:GREGORIAN\r\n")
        data.tasks.filter { !it.done }.forEach { t ->
            val date = runCatching { java.time.LocalDate.parse(t.date) }.getOrNull() ?: return@forEach
            val day = date.format(DateTimeFormatter.ofPattern("yyyyMMdd"))
            sb.append("BEGIN:VEVENT\r\n")
            sb.append("UID:").append(t.id).append("@zhaoxi\r\n")
            sb.append("DTSTAMP:").append(stamp).append("\r\n")
            val time = runCatching { java.time.LocalTime.parse(t.time ?: "") }.getOrNull()
            if (time == null) {
                val next = date.plusDays(1).format(DateTimeFormatter.ofPattern("yyyyMMdd"))
                sb.append("DTSTART;VALUE=DATE:").append(day).append("\r\n")
                sb.append("DTEND;VALUE=DATE:").append(next).append("\r\n")
            } else {
                val hm = time.format(DateTimeFormatter.ofPattern("HHmmss"))
                val end = time.plusMinutes(60)
                sb.append("DTSTART;TZID=Asia/Shanghai:").append(day).append("T").append(hm).append("\r\n")
                sb.append("DTEND;TZID=Asia/Shanghai:").append(day).append("T")
                    .append(end.format(DateTimeFormatter.ofPattern("HHmmss"))).append("\r\n")
            }
            sb.append("SUMMARY:").append(icsEsc(t.title)).append("\r\n")
            val desc = listOf(t.type.label, t.objectName ?: "", t.note).filter { it.isNotBlank() }.joinToString(" · ")
            if (desc.isNotBlank()) sb.append("DESCRIPTION:").append(icsEsc(desc)).append("\r\n")
            if (time != null) {
                sb.append("BEGIN:VALARM\r\nACTION:DISPLAY\r\nDESCRIPTION:").append(icsEsc(t.title))
                    .append("\r\nTRIGGER:-PT30M\r\nEND:VALARM\r\n")
            }
            sb.append("END:VEVENT\r\n")
        }
        sb.append("END:VCALENDAR\r\n")
        return sb.toString()
    }

    /** 写出 .ics 到缓存目录并返回可分享 URI，供系统日历 / 分享面板导入。 */
    fun exportIcs(context: Context, data: AppData, now: LocalDateTime = LocalDateTime.now()): ExportResult {
        val fileName = "朝夕日程-${now.format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))}.ics"
        val text = buildIcs(data, now)
        val bytes = text.toByteArray(Charsets.UTF_8)
        val dir = File(context.cacheDir, "calendar").apply { mkdirs() }
        val file = File(dir, fileName)
        return runCatching {
            file.writeBytes(bytes)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            ExportResult(true, fileName, file.absolutePath, "已生成日历文件，共 ${data.tasks.count { !it.done }} 项待办", uri, bytes.size)
        }.getOrElse { e ->
            ExportResult(false, fileName, "", "导出日历失败：${e.message ?: "未知错误"}", null, bytes.size)
        }
    }

    /** 调起系统日历 / 分享面板导入 .ics。 */
    fun icsShareIntent(uri: Uri): Intent {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/calendar"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, "导入到手机日历").apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    }

    /** 解析备份 JSON（兼容裸 data 与完整备份两种结构）。 */
    fun parseBackup(raw: String): ImportResult {
        if (raw.isBlank()) return ImportResult(false, null, "文件是空的")
        return runCatching {
            val root = JSONObject(raw)
            val dataObj = root.optJSONObject("data") ?: root
            if (!dataObj.has("tasks") && !dataObj.has("habits") && !dataObj.has("courses")) {
                return ImportResult(false, null, "这不像朝夕的备份文件")
            }
            val data = TaskStore.decode(dataObj.toString())
            val count = data.tasks.size + data.habits.size + data.courses.size + data.exams.size
            ImportResult(true, data, "已读取 $count 项数据，确认后写入")
        }.getOrElse { e ->
            ImportResult(false, null, "解析失败：${e.message ?: "格式不正确"}")
        }
    }
}
