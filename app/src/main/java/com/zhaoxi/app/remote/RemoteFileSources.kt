package com.zhaoxi.app.remote

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import java.io.File

/**
 * 打印店式「从哪里选文件」的来源探测：
 * - 手机相册 / 手机文档：走系统 PhotoPicker / SAF；
 * - 微信 / QQ 的文档与相册：
 *   · 聊天里保存的照片、视频通常已进系统相册，选「手机相册」即可；
 *   · 文档在 Android 10 及以下可直接扫描常见外部目录；Android 11+ 受分区存储限制，
 *     提供「授权微信 / QQ 文件夹」（ACTION_OPEN_DOCUMENT_TREE，取一次权限即可长期列目录），
 *     以及最通用的「在微信 / QQ 里点分享 → 朝夕」（Activity 接收 EXTRA_STREAM 后直接发出）。
 */
object RemoteFileSources {
    val WECHAT_DIRS = listOf(
        "Android/data/com.tencent.mm/MicroMsg/Download",
        "Tencent/MicroMsg/Download",
        "Download/WeChat",
        "Download/微信文件"
    )
    val QQ_DIRS = listOf(
        "Android/data/com.tencent.mobileqq/Download",
        "Android/data/com.tencent.mobileqq/TBS",
        "Tencent/QQfile_recv",
        "Download/QQfile_recv",
        "Download/QQ"
    )

    /** Android 10 及以下或已获全部文件访问权时，可直接列第三方应用外部目录。 */
    fun canDirectScan(context: Context): Boolean {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q) return true
        return runCatching {
            android.os.Environment.isExternalStorageManager()
        }.getOrDefault(false)
    }

    fun candidates(kind: String): List<String> = when (kind) {
        "wechat" -> WECHAT_DIRS
        "qq" -> QQ_DIRS
        else -> emptyList()
    }

    /** 扫描一组候选目录，返回最近修改的文件（去重、按时间倒序）。 */
    fun scanDirs(paths: List<String>, max: Int = 40): List<File> {
        val root = Environment.getExternalStorageDirectory() ?: return emptyList()
        val out = LinkedHashMap<String, File>()
        for (rel in paths) {
            val dir = File(root, rel)
            if (!dir.isDirectory) continue
            val list = runCatching { dir.listFiles() }.getOrNull() ?: continue
            for (f in list) {
                if (f.isFile && f.length() > 0L) out[f.absolutePath] = f
            }
        }
        return out.values.sortedByDescending { it.lastModified() }.take(max)
    }

    /** 通过已授权的目录树 Uri 列出直接子文件（不依赖 DocumentFile 库）。 */
    fun listTree(context: Context, treeUri: Uri, max: Int = 60): List<PickedFile> {
        val cr = context.contentResolver
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return emptyList()
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val out = ArrayList<PickedFile>()
        runCatching {
            cr.query(children, cols, null, null, null)?.use { c ->
                while (c.moveToNext() && out.size < max) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    val size = c.getLong(2)
                    val mime = c.getString(3) ?: RemoteFileStore.guessMime(name)
                    val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                    out.add(PickedFile(uri, RemoteFileProtocol.safeName(name), mime, size))
                }
            }
        }
        return out
    }

    fun openTreePicker(): Intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(
        Intent.FLAG_GRANT_READ_URI_PERMISSION or
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
    )

    fun openDocsPicker(): Intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
        type = "*/*"
        addCategory(Intent.CATEGORY_OPENABLE)
        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
    }

    fun openGalleryPicker(): Intent = Intent(Intent.ACTION_GET_CONTENT).apply {
        type = "*/*"
        putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*"))
        addCategory(Intent.CATEGORY_OPENABLE)
        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
    }

    /** 纯包可见性查询：绝不触发 startActivity，严禁在组合期调用 launchApp 当判断条件（否则轮询重组会无限拉起微信/分身选择器）。 */
    fun isAppInstalled(context: Context, pkg: String): Boolean =
        runCatching { context.packageManager.getLaunchIntentForPackage(pkg) != null }.getOrDefault(false)

    fun launchApp(context: Context, pkg: String): Boolean {
        val intent = runCatching { context.packageManager.getLaunchIntentForPackage(pkg) }.getOrNull() ?: return false
        return runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }
}
