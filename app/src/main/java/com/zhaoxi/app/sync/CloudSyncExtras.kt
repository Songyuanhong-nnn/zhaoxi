package com.zhaoxi.app.sync

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.mutableIntStateOf
import com.zhaoxi.app.data.AppData
import com.zhaoxi.app.data.PhotoStore
import com.zhaoxi.app.data.SyncMerge
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.device.DeviceInfo
import com.zhaoxi.app.state.ZhaoxiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** 通知界面本机头像/昵称偏好已被云端同步刷新（ProfileScreen 用它触发 re-read prefs）。 */
object CloudSyncBus {
    val revision = mutableIntStateOf(0)
    var lastSummary: String = ""
    fun notifyChanged(msg: String = "") {
        lastSummary = msg
        revision.intValue = revision.intValue + 1
    }
}

data class CloudProfileFull(
    val name: String,
    val avatar: String,
    val stage: String,
    val avatarImg: String,
    val prefsJson: String,
    val updatedAtMs: Long
)

data class CloudDeviceItem(
    val deviceId: String,
    val deviceName: String,
    val platform: String,
    val model: String,
    val osInfo: String,
    val appVersion: String,
    val active: Boolean,
    val lastSeenMs: Long
)

data class FeedbackHistoryItem(val id: Long, val category: String, val title: String, val content: String, val status: String, val createdAt: String)
data class CloudSyncResult(val ok: Boolean, val message: String, val remoteRevoked: Boolean = false)

/**
 * v2.15：昵称/头像/资料跨设备全量同步 + 多设备同时登录与设备管理 + 用户反馈云存储。
 * 复用 CloudAuth 的 token 自动续期；业务表均已在服务端配置 RLS（owner_id = auth.uid()）。
 */
object CloudSyncExtras {
    private const val PREFS = "zhaoxi_sync_extras"
    private const val K_LAST_PROF_TS = "last_known_profile_ts"
    private const val K_AVATAR_CACHE = "avatar_b64_cache"
    private const val K_LAST_FULL_SYNC = "last_full_sync_at"
    private const val K_AUTO_SYNC = "auto_sync_enabled"

    private val syncMutex = Mutex()

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun uiAvatarPrefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("zhaoxi_profile_ui", Context.MODE_PRIVATE)

    private class R(val code: Int, val body: String)

    private fun req(method: String, url: String, token: String?, body: JSONObject?, extra: Map<String, String> = emptyMap()): R {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 12_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("x-wb-webapp-access-key", CloudAuth.publishableKey())
            if (!token.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            extra.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            if (body != null) conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            return R(code, text)
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    private suspend fun token(ctx: Context): String? = CloudAuth.currentAccessToken(ctx)

    private fun tableUrl(table: String): String = "${CloudAuth.cloudBaseUrl()}/.cloud/database/rest/$table"

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun isoNow(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }

    private fun parseIsoMs(s: String): Long {
        if (s.isBlank()) return 0L
        val patterns = listOf("yyyy-MM-dd'T'HH:mm:ss.SSSX", "yyyy-MM-dd'T'HH:mm:ssX", "yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mm:ssXXX")
        for (p in patterns) {
            val t = runCatching { SimpleDateFormat(p, Locale.US).parse(s)?.time }.getOrNull()
            if (t != null) return t
        }
        return 0L
    }

    private fun appVersion(ctx: Context): String = runCatching {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        pi.versionName ?: "2.15.0"
    }.getOrDefault("2.15.0")

    private fun errMsg(r: R): String {
        val o = runCatching { JSONObject(r.body) }.getOrNull()
        val msg = o?.optString("message").orEmpty().ifBlank { o?.optString("error_description").orEmpty() }.ifBlank { o?.optString("msg").orEmpty() }
        if (r.code == 401) return "登录已过期或无权访问，请重新登录"
        return if (msg.isNotBlank()) msg else "云服务返回 HTTP ${r.code}"
    }

    /* ---------------- 头像图片压缩与本地还原 ---------------- */

    fun encodeAvatarUri(ctx: Context, uri: Uri): String? = runCatching {
        val ins = ctx.contentResolver.openInputStream(uri) ?: return null
        val raw = BitmapFactory.decodeStream(ins) ?: return null
        ins.close()
        val side = minOf(raw.width, raw.height)
        val x0 = (raw.width - side) / 2
        val y0 = (raw.height - side) / 2
        val square = Bitmap.createBitmap(raw, x0, y0, side, side)
        val scaled = Bitmap.createScaledBitmap(square, 128, 128, true)
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 72, baos)
        val b64 = android.util.Base64.encodeToString(baos.toByteArray(), android.util.Base64.NO_WRAP)
        val dataUrl = "data:image/jpeg;base64,$b64"
        if (dataUrl.length > 78_000) null else dataUrl
    }.getOrNull()

    private fun writeCloudAvatarFile(ctx: Context, dataUrl: String): String? {
        if (!dataUrl.startsWith("data:image")) return null
        val b64 = dataUrl.substringAfter(",")
        val bytes = runCatching { android.util.Base64.decode(b64, android.util.Base64.DEFAULT) }.getOrNull() ?: return null
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        return runCatching {
            val name = "cloud_avatar.jpg"
            val f = PhotoStore.file(ctx, name)
            f.parentFile?.mkdirs()
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            name
        }.getOrNull()
    }

    private fun localAvatarBase64(ctx: Context): String {
        val ui = uiAvatarPrefs(ctx)
        val photo = ui.getString("avatar_photo", "").orEmpty()
        if (photo.isBlank() || !PhotoStore.exists(ctx, photo)) return ""
        val f = PhotoStore.file(ctx, photo)
        val bmp = BitmapFactory.decodeFile(f.absolutePath) ?: return ""
        val scaled = Bitmap.createScaledBitmap(bmp, 128, 128, true)
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 72, baos)
        val dataUrl = "data:image/jpeg;base64," + android.util.Base64.encodeToString(baos.toByteArray(), android.util.Base64.NO_WRAP)
        return if (dataUrl.length <= 78_000) dataUrl else ""
    }

    /* ---------------- 账号资料（昵称 / 头像 / 学段 / 界面偏好）同步 ---------------- */

    suspend fun pushProfile(ctx: Context, state: ZhaoxiState, name: String, avatarEmoji: String, stage: String, avatarImgDataUrl: String? = null): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val tk = token(ctx) ?: return@withContext false to "请先登录后再同步"
        val cleanName = name.trim().ifBlank { "同学" }.take(16)
        val cleanEmoji = avatarEmoji.trim().take(4)
        val cleanStage = stage.trim().take(12)
        val img = when {
            avatarImgDataUrl != null -> avatarImgDataUrl
            else -> prefs(ctx).getString(K_AVATAR_CACHE, "") ?: ""
        }
        // 若本地已有照片头像且尚未缓存则读取压缩
        val finalImg = if (img.isNotBlank()) img else {
            val emojiActive = uiAvatarPrefs(ctx).getString("avatar_emoji", "").orEmpty()
            if (emojiActive.isBlank()) localAvatarBase64(ctx) else ""
        }
        prefs(ctx).edit().putString(K_AVATAR_CACHE, finalImg).apply()

        val prefsJson = JSONObject().apply {
            put("layout_mode", DeviceInfo.layoutMode(ctx))
            put("board_name", CloudAuth.boardName(ctx))
        }.toString()

        val body = JSONObject().apply {
            put("name", cleanName)
            put("avatar", cleanEmoji)
            put("stage", cleanStage)
            put("avatar_img", finalImg)
            put("prefs_json", prefsJson)
            put("profile_updated_at", isoNow())
            put("updated_at", isoNow())
        }
        val r = req("POST", "${tableUrl("user_profiles")}?on_conflict=owner_id", tk, body, mapOf("Prefer" to "resolution=merge-duplicates,return=minimal"))
        if (r.code !in 200..299) return@withContext false to errMsg(r)

        // 同步更新本机资料与排行榜昵称头像
        withContext(Dispatchers.Main) {
            state.applyCloudMergedData(state.data.copy(name = cleanName.take(8).ifBlank { cleanName.take(1) }, profile = state.data.profile.copy(stage = cleanStage.ifBlank { state.data.profile.stage })))
            val ui = uiAvatarPrefs(ctx).edit()
            if (cleanEmoji.isNotBlank() && avatarImgDataUrl.isNullOrBlank()) ui.putString("avatar_emoji", cleanEmoji).remove("avatar_photo")
            ui.apply()
        }
        CloudAuth.setAvatarEmoji(ctx, cleanEmoji)
        CloudAuth.setBoardName(ctx, cleanName)
        CloudAuth.syncScore(ctx, cleanName, state.data.focus.earned.toLong(), CloudAuth.usageSec(ctx), state.data.focus.minutes.toLong(), stage = cleanStage, avatar = cleanEmoji)
        prefs(ctx).edit().putLong(K_LAST_PROF_TS, System.currentTimeMillis()).apply()
        CloudSyncBus.notifyChanged("资料已同步到云端")
        true to "昵称、头像与学段已同步到云端（其他设备登录后自动同步）"
    }

    suspend fun pullProfileIfNewer(ctx: Context, state: ZhaoxiState, force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        val tk = token(ctx) ?: return@withContext false
        val r = req("GET", "${tableUrl("user_profiles")}?select=name,avatar,stage,avatar_img,prefs_json,profile_updated_at&limit=1", tk, null)
        if (r.code !in 200..299) return@withContext false
        val arr = runCatching { JSONArray(r.body) }.getOrNull() ?: return@withContext false
        val o = arr.optJSONObject(0) ?: return@withContext false
        val remoteMs = parseIsoMs(o.optString("profile_updated_at"))
        val lastKnown = prefs(ctx).getLong(K_LAST_PROF_TS, 0L)
        if (!force && remoteMs <= lastKnown + 1000L) return@withContext false

        val name = o.optString("name", "").trim()
        val avatar = o.optString("avatar", "")
        val stage = o.optString("stage", "")
        val avatarImg = o.optString("avatar_img", "")
        if (avatarImg.isNotBlank()) prefs(ctx).edit().putString(K_AVATAR_CACHE, avatarImg).apply()

        withContext(Dispatchers.Main) {
            val newName = if (name.isNotBlank()) name.take(8) else state.data.name
            val newStage = if (stage.isNotBlank()) stage else state.data.profile.stage
            state.applyCloudMergedData(state.data.copy(name = newName, profile = state.data.profile.copy(stage = newStage)))
            val ui = uiAvatarPrefs(ctx).edit()
            val savedPhoto = if (avatarImg.isNotBlank()) writeCloudAvatarFile(ctx, avatarImg) else null
            if (savedPhoto != null) ui.putString("avatar_photo", savedPhoto).putString("avatar_emoji", "")
            else if (avatar.isNotBlank()) ui.putString("avatar_emoji", avatar).remove("avatar_photo")
            ui.apply()
        }
        if (avatar.isNotBlank()) CloudAuth.setAvatarEmoji(ctx, avatar)
        if (name.isNotBlank()) CloudAuth.setBoardName(ctx, name.take(16))
        runCatching {
            val pj = JSONObject(o.optString("prefs_json", "{}"))
            val lm = pj.optString("layout_mode", "")
            if (lm in setOf(DeviceInfo.MODE_AUTO, DeviceInfo.MODE_COMPACT, DeviceInfo.MODE_WIDE)) DeviceInfo.setLayoutMode(ctx, lm)
        }
        prefs(ctx).edit().putLong(K_LAST_PROF_TS, remoteMs.coerceAtLeast(System.currentTimeMillis() - 1000L)).apply()
        CloudSyncBus.notifyChanged("已从云端拉取最新昵称与头像")
        true
    }

    /* ---------------- 多设备同时登录与设备管理 ---------------- */

    /** 心跳登记本机；若本机被远程下线（active=false）返回 false，调用方应本地退出登录（不自动复活被踢设备）。 */
    suspend fun heartbeatDevice(ctx: Context): Boolean = withContext(Dispatchers.IO) {
        val tk = token(ctx) ?: return@withContext true
        val devId = DeviceInfo.deviceId(ctx)
        val getR = req("GET", "${tableUrl("user_devices")}?select=active&device_id=eq.${enc(devId)}&limit=1", tk, null)
        if (getR.code !in 200..299) {
            // 新表尚未就绪或临时网络问题：不误踢用户
            return@withContext true
        }
        val existing = runCatching { JSONArray(getR.body).optJSONObject(0) }.getOrNull()
        if (existing != null && !existing.optBoolean("active", true)) return@withContext false
        val body = JSONObject().apply {
            put("device_id", devId)
            put("device_name", DeviceInfo.deviceName(ctx))
            put("platform", DeviceInfo.platformLabel())
            put("model", DeviceInfo.modelName())
            put("os_info", DeviceInfo.osInfo())
            put("app_version", appVersion(ctx))
            put("active", true)
            put("last_seen_at", isoNow())
        }
        val r = req("POST", "${tableUrl("user_devices")}?on_conflict=owner_id,device_id", tk, body, mapOf("Prefer" to "resolution=merge-duplicates,return=minimal"))
        r.code in 200..299 || r.code == 401
    }

    suspend fun listDevices(ctx: Context): Pair<List<CloudDeviceItem>, String?> = withContext(Dispatchers.IO) {
        val tk = token(ctx) ?: return@withContext emptyList<CloudDeviceItem>() to "请先登录"
        val r = req("GET", "${tableUrl("user_devices")}?select=device_id,device_name,platform,model,os_info,app_version,active,last_seen_at&order=last_seen_at.desc&limit=50", tk, null)
        if (r.code !in 200..299) return@withContext emptyList<CloudDeviceItem>() to errMsg(r)
        val arr = runCatching { JSONArray(r.body) }.getOrNull() ?: JSONArray()
        val out = ArrayList<CloudDeviceItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(
                CloudDeviceItem(
                    deviceId = o.optString("device_id"),
                    deviceName = o.optString("device_name"),
                    platform = o.optString("platform"),
                    model = o.optString("model"),
                    osInfo = o.optString("os_info"),
                    appVersion = o.optString("app_version"),
                    active = o.optBoolean("active", true),
                    lastSeenMs = parseIsoMs(o.optString("last_seen_at"))
                )
            )
        }
        out to null
    }

    suspend fun setDeviceActive(ctx: Context, targetDeviceId: String, active: Boolean): Boolean = withContext(Dispatchers.IO) {
        val tk = token(ctx) ?: return@withContext false
        val r = req("PATCH", "${tableUrl("user_devices")}?device_id=eq.${enc(targetDeviceId)}", tk, JSONObject().put("active", active))
        r.code in 200..299
    }

    suspend fun deleteDeviceRecord(ctx: Context, targetDeviceId: String): Boolean = withContext(Dispatchers.IO) {
        val tk = token(ctx) ?: return@withContext false
        val r = req("DELETE", "${tableUrl("user_devices")}?device_id=eq.${enc(targetDeviceId)}", tk, null)
        r.code in 200..299
    }

    /* ---------------- 全量数据快照合并同步（任务 / 日程本日记 / 签到打卡） ---------------- */

    fun autoSyncEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(K_AUTO_SYNC, true)
    fun setAutoSyncEnabled(ctx: Context, enabled: Boolean) { prefs(ctx).edit().putBoolean(K_AUTO_SYNC, enabled).apply() }

    suspend fun fullSyncNow(ctx: Context, state: ZhaoxiState, force: Boolean = true): CloudSyncResult = withContext(Dispatchers.IO) {
        if (!CloudAuth.hasSession(ctx)) return@withContext CloudSyncResult(false, "当前为体验账号，云端同步受限，请先登录朝夕账号后再同步")
        syncMutex.withLock {
            val lastAt = prefs(ctx).getLong(K_LAST_FULL_SYNC, 0L)
            if (!force && System.currentTimeMillis() - lastAt < 90_000L) return@withContext CloudSyncResult(true, "刚刚已同步过")

            // 1. 心跳检查本机是否被远程下线
            val alive = heartbeatDevice(ctx)
            if (!alive) {
                withContext(Dispatchers.Main) { CloudAuth.signOut(ctx) }
                return@withContext CloudSyncResult(false, "本设备已被你在其他设备上远程下线，已退出当前登录", remoteRevoked = true)
            }

            // 2. 拉取昵称头像资料（若云端较新）
            pullProfileIfNewer(ctx, state, force = false)

            // 3. 拉取全量数据快照并与本机无损合并
            val tk = token(ctx) ?: return@withContext CloudSyncResult(false, "登录状态失效，请重新登录")
            val getR = req("GET", "${tableUrl("user_sync_snapshots")}?select=tasks_json&limit=1", tk, null)
            if (getR.code !in 200..299) return@withContext CloudSyncResult(false, errMsg(getR))
            val rawPayload = runCatching { JSONArray(getR.body).optJSONObject(0)?.optString("tasks_json").orEmpty() }.getOrDefault("")
            val remoteData = if (rawPayload.isNotBlank() && rawPayload != "{}") runCatching { TaskStore.decode(rawPayload) }.getOrNull() else null
            val merged: AppData = withContext(Dispatchers.Main) {
                if (remoteData != null) {
                    val before = state.data
                    val m = SyncMerge.mergeAppData(before, remoteData.tasks, remoteData.diary, remoteData.checkins)
                    if (m.tasks != before.tasks || m.diary != before.diary || m.checkins != before.checkins) {
                        state.applyCloudMergedData(m)
                    }
                }
                state.data
            }

            // 4. 把合并后的并集上传回云端（其他设备下次同步时拿到同样数据）
            val current: AppData = withContext(Dispatchers.Main) { state.data }
            val uploadPayload = TaskStore.encode(AppData(tasks = current.tasks, diary = current.diary, checkins = current.checkins))
            val body = JSONObject().apply {
                put("tasks_json", uploadPayload)
                put("diary_json", "{}")
                put("habits_json", "[]")
                put("updated_at", isoNow())
            }
            val putR = req("POST", "${tableUrl("user_sync_snapshots")}?on_conflict=owner_id", tk, body, mapOf("Prefer" to "resolution=merge-duplicates,return=minimal"))
            if (putR.code !in 200..299) return@withContext CloudSyncResult(false, errMsg(putR))

            // 5. 资料也同步一遍（保证换设备昵称头像一致）
            val emoji = uiAvatarPrefs(ctx).getString("avatar_emoji", "").orEmpty()
            pushProfile(ctx, state, current.name.ifBlank { CloudAuth.boardName(ctx).ifBlank { "同学" } }, emoji, current.profile.stage)
            prefs(ctx).edit().putLong(K_LAST_FULL_SYNC, System.currentTimeMillis()).apply()
            val summary = "已同步：${current.tasks.size} 项任务日程 · ${current.diary.size} 篇日程本手记"
            CloudSyncBus.notifyChanged(summary)
            CloudSyncResult(true, summary)
        }
    }

    /* ---------------- 用户反馈上传云数据库 ---------------- */

    suspend fun submitFeedback(
        ctx: Context,
        category: String,
        title: String,
        content: String,
        contact: String,
        includeCrash: Boolean
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val text = content.trim()
        if (text.length < 2) return@withContext false to "请至少写 2 个字的具体问题或建议"
        val cat = when (category) { "feature", "experience", "other" -> category; else -> "bug" }
        val tk = if (CloudAuth.hasSession(ctx)) token(ctx) else null
        val crashText = if (includeCrash) com.zhaoxi.app.crash.CrashGuard.lastCrash(ctx).orEmpty().take(20_000) else ""
        val body = JSONObject().apply {
            put("category", cat)
            put("title", title.trim().take(80))
            put("content", text.take(3000))
            put("contact", contact.trim().take(120))
            put("app_version", appVersion(ctx))
            put("platform", DeviceInfo.platformLabel())
            put("device_model", DeviceInfo.modelName())
            put("os_info", DeviceInfo.osInfo())
            put("crash_log", crashText)
        }
        // 注意：不传 Prefer: return=representation（未登录访客无 SELECT 权限，回读会 401；最小返回即可）
        val r = req("POST", tableUrl("feedback"), tk, body)
        if (r.code !in 200..299) return@withContext false to errMsg(r)
        if (includeCrash && crashText.isNotBlank()) com.zhaoxi.app.crash.CrashGuard.clearCrash(ctx)
        true to "已上传到云端反馈库，开发者会在数据库中查看处理，感谢你的反馈！"
    }

    suspend fun myFeedback(ctx: Context): List<FeedbackHistoryItem> = withContext(Dispatchers.IO) {
        val tk = token(ctx) ?: return@withContext emptyList()
        val r = req("GET", "${tableUrl("feedback")}?select=id,category,title,content,status,created_at&order=created_at.desc&limit=30", tk, null)
        if (r.code !in 200..299) return@withContext emptyList()
        val arr = runCatching { JSONArray(r.body) }.getOrNull() ?: return@withContext emptyList()
        val out = ArrayList<FeedbackHistoryItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(FeedbackHistoryItem(o.optLong("id"), o.optString("category"), o.optString("title"), o.optString("content"), o.optString("status"), o.optString("created_at").take(16).replace("T", " ")))
        }
        out
    }
}
