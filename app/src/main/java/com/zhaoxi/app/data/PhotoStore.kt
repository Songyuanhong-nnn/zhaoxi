package com.zhaoxi.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max

/**
 * v2.10：回忆录 / 日记的照片仓库。
 * 所有照片都压缩后存进 App 私有目录 filesDir/photos，只把文件名写进数据；换机备份不携带二进制。
 */
object PhotoStore {
    private const val MAX_EDGE = 1600
    private val cache = object : android.util.LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun dir(context: Context): File = File(context.applicationContext.filesDir, "photos").also { it.mkdirs() }

    fun file(context: Context, name: String): File = File(dir(context), name)

    fun exists(context: Context, name: String): Boolean = file(context, name).isFile

    fun delete(context: Context, name: String) {
        cache.remove(name)
        runCatching { file(context, name).delete() }
    }

    /** 把相册 / 相机给出的 Uri 压缩保存为本应用的本地照片，返回文件名；失败返回 null。 */
    fun importUri(context: Context, uri: Uri): String? = runCatching {
        val ctx = context.applicationContext
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > MAX_EDGE) sample *= 2
        var bmp = ctx.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val rotated = runCatching {
            ctx.contentResolver.openInputStream(uri)?.use { ins ->
                val exif = ExifInterface(ins)
                val deg = when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
                if (deg != 0f) {
                    val m = Matrix().apply { postRotate(deg) }
                    Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true).also { if (it != bmp) bmp.recycle() }
                } else bmp
            } ?: bmp
        }.getOrDefault(bmp)
        bmp = rotated
        val name = "p_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg"
        val out = file(ctx, name)
        FileOutputStream(out).use { fos -> bmp.compress(Bitmap.CompressFormat.JPEG, 86, fos) }
        bmp.recycle()
        BitmapFactory.decodeFile(out.absolutePath)?.let { decoded ->
            if (max(decoded.width, decoded.height) > 480) {
                val scaled = Bitmap.createScaledBitmap(decoded, (decoded.width * 480f / max(decoded.width, decoded.height)).toInt().coerceAtLeast(1), (decoded.height * 480f / max(decoded.width, decoded.height)).toInt().coerceAtLeast(1), true)
                if (scaled != decoded) decoded.recycle()
                cache.put(name, scaled)
            } else cache.put(name, decoded)
        }
        name
    }.getOrNull()

    /** 读取照片（带内存缓存）；maxEdge 用于缩略图解码。 */
    fun load(context: Context, name: String, maxEdge: Int = 1200): Bitmap? {
        if (name.isBlank()) return null
        if (maxEdge <= 600) cache.get(name)?.let { return it }
        val f = file(context, name)
        if (!f.isFile) return null
        return runCatching {
            val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.absolutePath, b)
            var s = 1
            while (max(b.outWidth, b.outHeight) / s > maxEdge) s *= 2
            BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = s })
        }.getOrNull()
    }

    fun uriFor(context: Context, name: String): Uri =
        FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file(context, name))

    fun urisFor(context: Context, names: List<String>): ArrayList<Uri> {
        val out = ArrayList<Uri>()
        names.forEach { n -> if (exists(context, n)) runCatching { out.add(uriFor(context, n)) } }
        return out
    }
}

/** Compose 里显示本地照片：自动后台解码、失败显示占位。 */
@Composable
fun LocalPhoto(
    name: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    maxEdge: Int = 800,
    placeholder: @Composable () -> Unit = {
        Box(modifier, contentAlignment = Alignment.Center) { CircularProgressIndicator(strokeWidth = 2.dp) }
    }
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val bmp by produceState<ImageBitmap?>(initialValue = null, name) {
        value = withContext(Dispatchers.IO) { PhotoStore.load(ctx, name, maxEdge)?.asImageBitmap() }
    }
    bmp?.let { Image(bitmap = it, contentDescription = null, contentScale = contentScale, modifier = modifier) } ?: placeholder()
}

private val Int.dp get() = androidx.compose.ui.unit.Dp(this.toFloat())
