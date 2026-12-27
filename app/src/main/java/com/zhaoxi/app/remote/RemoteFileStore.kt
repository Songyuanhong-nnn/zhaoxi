package com.zhaoxi.app.remote

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream

/** 已落盘文件的引用：content:// 或 App 外部私有目录 File。 */
data class SavedFile(
    val uri: Uri?,
    val file: File?,
    val name: String,
    val mime: String,
    val relativePath: String
) {
    val displayLocation: String get() = relativePath
}

/** 从系统选择器 / 微信 / QQ 分享过来的 Uri 解析出的待发文件元信息。 */
data class PickedFile(
    val uri: Uri,
    val name: String,
    val mime: String,
    val size: Long
)

/**
 * 文件落盘与 Uri 解析：
 * - Android 10+ 写 MediaStore（相册进 Pictures/Zhaoxi、视频进 Movies/Zhaoxi、文档进 Download/Zhaoxi），无需存储权限；
 * - Android 9 及以下写公共目录（需 WRITE_EXTERNAL_STORAGE），无权限退回 App 外部私有目录；
 * - 读取任意 content:// Uri 的名称与大小，供发送前展示。
 */
object RemoteFileStore {

    fun resolve(context: Context, uri: Uri): PickedFile? {
        val cr = context.contentResolver
        var name: String? = null
        var size = -1L
        runCatching {
            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c: Cursor ->
                if (c.moveToFirst()) {
                    val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val si = c.getColumnIndex(OpenableColumns.SIZE)
                    if (ni >= 0) name = c.getString(ni)
                    if (si >= 0) size = c.getLong(si)
                }
            }
        }
        if (name.isNullOrBlank()) name = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "file"
        val mime = runCatching { cr.getType(uri) }.getOrNull()
            ?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: guessMime(name!!)
        return PickedFile(uri, RemoteFileProtocol.safeName(name!!), mime, size)
    }

    fun guessMime(name: String): String = when (RemoteFileProtocol.kindOf("", name)) {
        RemoteFileProtocol.Kind.IMAGE -> "image/jpeg"
        RemoteFileProtocol.Kind.VIDEO -> "video/mp4"
        RemoteFileProtocol.Kind.DOC -> "application/octet-stream"
        RemoteFileProtocol.Kind.OTHER -> "application/octet-stream"
    }

    /** 为目标文件打开输出流，并返回一个稍后可用于 finish / delete 的句柄。 */
    fun openTarget(context: Context, name: String, mime: String): Pair<OutputStream, SavedFile>? {
        val safe = RemoteFileProtocol.safeName(name)
        val kind = RemoteFileProtocol.kindOf(mime, safe)
        val sub = RemoteFileProtocol.saveSubdir(kind)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = when (kind) {
                RemoteFileProtocol.Kind.IMAGE -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                RemoteFileProtocol.Kind.VIDEO -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                else -> MediaStore.Downloads.EXTERNAL_CONTENT_URI
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, uniqueDisplayName(context, safe, collection))
                put(MediaStore.MediaColumns.MIME_TYPE, mime.ifBlank { guessMime(safe) })
                put(MediaStore.MediaColumns.RELATIVE_PATH, sub)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = runCatching { context.contentResolver.insert(collection, values) }.getOrNull() ?: return null
            val out = runCatching { context.contentResolver.openOutputStream(uri) }.getOrNull() ?: runCatching {
                context.contentResolver.delete(uri, null, null)
            }.let { return null }
            return out to SavedFile(uri, null, safe, mime, sub)
        }
        // Android 9 / 8：公共目录（需权限），否则退回外部私有目录
        val publicBase = when (kind) {
            RemoteFileProtocol.Kind.IMAGE -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            RemoteFileProtocol.Kind.VIDEO -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
            else -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        }
        val writable = publicBase?.let { File(it, "Zhaoxi") }?.takeIf { it.exists() || it.mkdirs() }
            ?: File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir, "Zhaoxi")
                .also { it.mkdirs() }
        val file = File(writable, uniqueFileName(safe, writable))
        val out = runCatching { FileOutputStream(file) }.getOrNull() ?: return null
        val loc = if (writable.absolutePath.startsWith(publicBase?.absolutePath ?: "\u0000")) sub else "Android/data/${context.packageName}/files/Download/Zhaoxi"
        return out to SavedFile(null, file, safe, mime, loc)
    }

    /** 传输成功：清除 MediaStore IS_PENDING 或保持文件；失败：删除半成品。 */
    fun finish(context: Context, saved: SavedFile, ok: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && saved.uri != null) {
            runCatching {
                val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                context.contentResolver.update(saved.uri, values, null, null)
            }
            if (!ok) runCatching { context.contentResolver.delete(saved.uri, null, null) }
        } else if (!ok) {
            runCatching { saved.file?.delete() }
        }
    }

    /** 打开已接收文件的系统查看器。 */
    fun openIntent(context: Context, saved: SavedFile): Intent? {
        val uri = saved.uri ?: saved.file?.let { f ->
            runCatching { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f) }.getOrNull()
        } ?: return null
        val mime = saved.mime.ifBlank { guessMime(saved.name) }
        return Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun uniqueDisplayName(context: Context, name: String, collection: Uri): String {
        val dot = name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var candidate = name
        var i = 1
        while (i <= 40) {
            val exists = runCatching {
                context.contentResolver.query(
                    collection, arrayOf(MediaStore.MediaColumns._ID),
                    "${MediaStore.MediaColumns.DISPLAY_NAME}=?", arrayOf(candidate), null
                )?.use { it.moveToFirst() } == true
            }.getOrDefault(false)
            if (!exists) return candidate
            candidate = "$stem ($i)$ext"
            i++
        }
        return candidate
    }

    private fun uniqueFileName(name: String, dir: File): String {
        val dot = name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var candidate = name
        var i = 1
        while (File(dir, candidate).exists() && i <= 40) {
            candidate = "$stem ($i)$ext"
            i++
        }
        return candidate
    }

    /** 清理 3 天前的发送缓存与传输临时文件，避免大视频长期占空间。 */
    fun cleanupOldCache(context: Context) {
        val cutoff = System.currentTimeMillis() - 3L * 24 * 60 * 60 * 1000
        for (dir in listOf(File(context.cacheDir, "zhaoxi_send"), File(context.cacheDir, "transfer"))) {
            runCatching {
                dir.listFiles()?.forEach { f -> if (f.lastModified() < cutoff) runCatching { f.delete() } }
            }
        }
    }

    /**
     * 从已打开的文件描述符复制到缓存：主线程先 openFileDescriptor 拿到读权限，
     * 后台线程再流式复制，避免 ACTION_SEND 的临时 URI 权限在异步线程失效。
     */
    fun copyFromFd(context: Context, fd: java.io.FileDescriptor, name: String): File? {
        val dir = File(context.cacheDir, "zhaoxi_send").also { it.mkdirs() }
        val dst = File(dir, "send_${System.currentTimeMillis()}_${(1000..9999).random()}_${RemoteFileProtocol.safeName(name)}")
        return try {
            java.io.FileInputStream(fd).use { inp -> FileOutputStream(dst).use { out -> inp.copyTo(out, RemoteFileProtocol.CHUNK_SIZE) } }
            dst
        } catch (t: Throwable) {
            android.util.Log.w("ZhaoxiShare", "copyFromFd failed: $name", t)
            runCatching { dst.delete() }
            null
        }
    }

    /** 把 Uri 复制到缓存文件，供发送时流式读取与计算 SHA-256。 */
    fun copyToCache(context: Context, uri: Uri, name: String): File? {
        val dir = File(context.cacheDir, "zhaoxi_send").also { it.mkdirs() }
        val dst = File(dir, "send_${System.currentTimeMillis()}_${(1000..9999).random()}_${RemoteFileProtocol.safeName(name)}")
        val input: InputStream = runCatching { context.contentResolver.openInputStream(uri) }.getOrNull() ?: return null
        return try {
            input.use { inp -> FileOutputStream(dst).use { out -> inp.copyTo(out, RemoteFileProtocol.CHUNK_SIZE) } }
            dst
        } catch (t: Throwable) {
            android.util.Log.w("ZhaoxiShare", "copyToCache failed: $uri", t)
            runCatching { dst.delete() }
            null
        }
    }
}
