package com.zhaoxi.app.ai

import android.content.Context
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.sync.CloudAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class AiQuotaException(val code: String, msg: String, val quota: AiQuotaClient.AiQuota? = null) : Exception(msg)

/**
 * 云端 AI 次数客户端（框架对接 Agnes 服务端代理，Key 只在服务器 .env，APK 里没有任何 Agnes 私钥）。
 * 配额由 Postgres SECURITY DEFINER RPC 原子扣减（auth.uid() 绑定登录账号）：
 *  - 智能拆解（AI 版）：每用户每天免费 2 次，用完扣加油余额（购买 / 邀请码获得）；本地 NLP 拆解永远免费不限次。
 *  - OCR 低置信 AI 复核：每用户每月免费 4 次，且仅当本地置信度 < 0.85 才允许调用，用完扣加油余额。
 */
object AiQuotaClient {
    private const val SHARECODE = "2D3TVCPQPK"

    data class AiQuota(
        val parseLimit: Int = 2,
        val parseUsed: Int = 0,
        val parseFreeLeft: Int = 2,
        val parseExtraLeft: Int = 0,
        val ocrLimit: Int = 4,
        val ocrUsed: Int = 0,
        val ocrFreeLeft: Int = 4,
        val ocrExtraLeft: Int = 0,
        val loggedIn: Boolean = true,
        val providerReady: Boolean = false
    ) {
        val parseTotalLeft: Int get() = parseFreeLeft + parseExtraLeft
        val ocrTotalLeft: Int get() = ocrFreeLeft + ocrExtraLeft
    }

    data class AiOrderInfo(
        val orderNo: String,
        val title: String,
        val priceCents: Int,
        val parseCredits: Int,
        val ocrCredits: Int,
        val status: String,
        val timeLabel: String = ""
    ) {
        val priceYuan: String get() = "¥" + String.format(java.util.Locale.US, "%.2f", priceCents / 100.0)
        val statusLabel: String get() = when (status) { "paid" -> "已到账"; "cancelled" -> "已取消"; else -> "待确认收款" }
    }

    data class PackageInfo(
        val id: String, val title: String, val priceCents: Int,
        val parseCredits: Int, val ocrCredits: Int, val hint: String
    ) {
        val priceYuan: String get() = "¥" + String.format(java.util.Locale.US, "%.2f", priceCents / 100.0)
    }

    val DEFAULT_PACKAGES = listOf(
        PackageInfo("parse_30", "智能拆解加油包 · 30次", 490, 30, 0, "赶 DDL / 论文季临时加量"),
        PackageInfo("parse_100", "智能拆解畅享包 · 100次", 1290, 100, 0, "重度拆解用户每天多次用"),
        PackageInfo("ocr_10", "OCR AI 复核包 · 10次", 390, 0, 10, "准考证复核 / 课表 AI 整理共用"),
        PackageInfo("combo_65", "学习组合包 · 50拆解+15复核", 990, 50, 15, "两类次数都包含，更划算")
    )

    fun parseQuotaJson(o: JSONObject, loggedIn: Boolean = true, providerReady: Boolean = false): AiQuota {
        fun nonNeg(key: String, def: Int) = o.optInt(key, def).coerceAtLeast(0)
        return AiQuota(
            parseLimit = nonNeg("parseLimit", 2),
            parseUsed = nonNeg("parseUsed", 0),
            parseFreeLeft = nonNeg("parseFreeLeft", 2),
            parseExtraLeft = nonNeg("parseExtraLeft", 0),
            ocrLimit = nonNeg("ocrLimit", 4),
            ocrUsed = nonNeg("ocrUsed", 0),
            ocrFreeLeft = nonNeg("ocrFreeLeft", 4),
            ocrExtraLeft = nonNeg("ocrExtraLeft", 0),
            loggedIn = loggedIn,
            providerReady = providerReady || o.optBoolean("providerReady", false)
        )
    }

    private fun mapType(label: String): TaskType = when {
        label.contains("作业") || label.contains("实验报告") -> TaskType.HOMEWORK
        label.contains("考") -> TaskType.EXAM
        label.contains("会") && !label.contains("约会") -> TaskType.MEETING
        label.contains("约会") || label.contains("社交") -> TaskType.DATE
        label.contains("旅") || label.contains("旅行") || label.contains("出行") -> TaskType.TRIP
        label.contains("餐") || label.contains("饭") -> TaskType.MEAL
        label.contains("电影") || label.contains("观影") -> TaskType.MOVIE
        label.contains("看病") || label.contains("医疗") || label.contains("医院") || label.contains("复诊") -> TaskType.MEDICAL
        label.contains("健身") || label.contains("运动") -> TaskType.FITNESS
        label.contains("购物") || label.contains("采购") -> TaskType.SHOPPING
        else -> TaskType.TASK
    }

    /** 把服务端已清洗的 AI 拆解数组映射为 TaskItem（纯函数，可单测；日期不合法用 todayIso 兜底）。 */
    fun mapAiItemsJson(itemsJson: String, todayIso: String, rawText: String): List<TaskItem> {
        val arr = runCatching { JSONArray(itemsJson) }.getOrNull() ?: return emptyList()
        val out = ArrayList<TaskItem>()
        for (i in 0 until arr.length().coerceAtMost(20)) {
            val o = arr.optJSONObject(i) ?: continue
            val title = o.optString("title", "").trim().take(40)
            if (title.isBlank()) continue
            val d = o.optString("date", "").trim()
            val date = if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(d)) d else todayIso
            val tm = o.optString("time", "").trim().let { t -> if (Regex("^\\d{2}:\\d{2}$").matches(t)) t else null }
            out.add(
                TaskItem(
                    id = TaskStore.newId("ai"),
                    title = title,
                    type = mapType(o.optString("type", "任务")),
                    date = date,
                    time = tm,
                    place = o.optString("place", "").trim().take(60),
                    confidence = 95,
                    source = "agnes_ai",
                    raw = rawText.take(200),
                    rawSegment = title
                )
            )
        }
        return out
    }

    private suspend fun callRpc(ctx: Context, name: String, body: JSONObject): JSONObject {
        val (code, text) = try { CloudAuth.aiRpc(ctx, name, body) } catch (e: Exception) {
            throw AiQuotaException("network", "连不上云端额度服务：${e.message?.take(40) ?: "网络异常"}")
        }
        val obj = runCatching { JSONObject(text) }.getOrNull()
        if (code == 401) {
            val msg = obj?.optString("error_description").orEmpty().ifBlank { obj?.optString("message").orEmpty() }
            throw AiQuotaException("login_required", msg.ifBlank { "登录凭证已失效，请重新登录" })
        }
        if (code !in 200..299 || obj == null) {
            val msg = obj?.optString("message").orEmpty().ifBlank { "额度服务响应异常（HTTP $code）" }
            throw AiQuotaException("rpc_error", msg)
        }
        if (obj.optString("code") == "login_required") {
            throw AiQuotaException("login_required", obj.optString("message", "请先登录朝夕账号"))
        }
        return obj
    }

    /** 已登录用户的 RPC 调用：遇到登录态失效时先强制续期一次再重试一次，避免已登录却提示未登录。 */
    private suspend fun callRpcAuthed(ctx: Context, name: String, body: JSONObject): JSONObject {
        try {
            return callRpc(ctx, name, body)
        } catch (e: AiQuotaException) {
            if (e.code != "login_required") throw e
        }
        val refreshed = runCatching { CloudAuth.forceRefreshSession(ctx) }.getOrDefault(false)
        if (!refreshed && !CloudAuth.hasSession(ctx)) throw AiQuotaException("login_required", "请先登录朝夕账号")
        return callRpc(ctx, name, body)
    }

    suspend fun status(ctx: Context): AiQuota {
        val providerReady = fetchProviderReady()
        if (!CloudAuth.hasSession(ctx)) return AiQuota(loggedIn = false, providerReady = providerReady)
        val o = runCatching { callRpcAuthed(ctx, "ai_quota_status", JSONObject()) }.getOrNull()
            ?: return AiQuota(loggedIn = CloudAuth.hasSession(ctx), providerReady = providerReady)
        return parseQuotaJson(o, loggedIn = true, providerReady = providerReady)
    }

    /** 查询公开健康检查（不需要登录），如实反映云端模型是否已接入。 */
    private suspend fun fetchProviderReady(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val url = "${CloudAuth.cloudBaseUrl()}/api/ai/health?sharecode=$SHARECODE"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000; readTimeout = 10000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("x-wb-webapp-access-key", CloudAuth.publishableKey())
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching false
                val t = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                JSONObject(t).optBoolean("providerReady", false)
            } finally { conn.disconnect() }
        }.getOrDefault(false)
    }

    suspend fun redeem(ctx: Context, code: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        try {
            val o = callRpcAuthed(ctx, "ai_redeem_code", JSONObject().put("p_code", code.trim()))
            (o.optBoolean("ok", false)) to o.optString("message", if (o.optBoolean("ok")) "兑换成功" else "兑换失败")
        } catch (e: AiQuotaException) {
            if (e.code == "login_required") false to "登录凭证已失效，请先重新登录朝夕账号（或检查网络后点「刷新额度」）"
            else false to (e.message ?: "兑换请求失败，请检查网络")
        } catch (e: Exception) {
            false to (e.message ?: "兑换请求失败，请检查网络")
        }
    }

    suspend fun createOrder(ctx: Context, packageId: String): Pair<AiOrderInfo?, String> {
        val o = runCatching { callRpcAuthed(ctx, "ai_create_order", JSONObject().put("p_package_id", packageId)) }
            .getOrElse {
                return null to if (it is AiQuotaException && it.code == "login_required") "登录凭证已失效，请重新登录后再下单"
                    else (it.message ?: "下单失败，请稍后再试")
            }
        if (!o.optBoolean("ok", false)) return null to o.optString("message", "下单失败")
        val jo = o.optJSONObject("order") ?: return null to "订单返回异常"
        return parseOrderJson(jo) to "订单已创建，支付确认后次数自动到账"
    }

    suspend fun myOrders(ctx: Context): List<AiOrderInfo> {
        val o = runCatching { callRpc(ctx, "ai_my_orders", JSONObject()) }.getOrNull() ?: return emptyList()
        val arr = o.optJSONArray("orders") ?: return emptyList()
        val out = ArrayList<AiOrderInfo>()
        for (i in 0 until arr.length()) {
            arr.optJSONObject(i)?.let { out.add(parseOrderJson(it)) }
        }
        return out
    }

    private fun parseOrderJson(jo: JSONObject) = AiOrderInfo(
        orderNo = jo.optString("order_no", ""),
        title = jo.optString("title", "加油包"),
        priceCents = jo.optInt("price_cents", 0),
        parseCredits = jo.optInt("parse_credits", 0),
        ocrCredits = jo.optInt("ocr_credits", 0),
        status = jo.optString("status", "pending"),
        timeLabel = jo.optString("time_label", "")
    )

    private class HttpResp(val code: Int, val body: String)

    private suspend fun postProxy(ctx: Context, path: String, payload: JSONObject): Pair<HttpResp, AiQuota?> = withContext(Dispatchers.IO) {
        val token = CloudAuth.currentAccessToken(ctx)
            ?: throw AiQuotaException("login_required", "请先登录朝夕账号再使用云端 AI 次数")
        val url = "${CloudAuth.cloudBaseUrl()}$path?sharecode=$SHARECODE"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 12_000
            readTimeout = 32_000 // 代理内 AI 最长 24s + 网络余量
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("x-wb-webapp-access-key", CloudAuth.publishableKey())
            // 平台外层网关会改写 /api/* 路由的标准 Authorization 头；用自定义头透传用户 JWT（服务端已实测通过）
            setRequestProperty("x-zx-user-token", token)
            setRequestProperty("Authorization", "Bearer $token")
        }
        try {
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val q = runCatching {
                JSONObject(text).optJSONObject("quota")?.let { qo -> parseQuotaJson(qo, loggedIn = true) }
            }.getOrNull()
            HttpResp(code, text) to q
        } finally { runCatching { conn.disconnect() } }
    }

    suspend fun aiParse(ctx: Context, text: String, todayIso: String, localDraft: List<TaskItem>): Result<Pair<List<TaskItem>, AiQuota>> {
        val draftArr = JSONArray().apply {
            localDraft.take(20).forEach { t ->
                put(JSONObject().apply {
                    put("title", t.title); put("date", t.date); put("time", t.time ?: "")
                    put("type", t.type.label); put("place", t.place)
                })
            }
        }
        val payload = JSONObject().apply {
            put("text", text.take(3800)); put("today", todayIso); put("localDraft", draftArr)
        }
        val (resp, q) = try {
            var first = postProxy(ctx, "/api/ai/parse", payload)
            if (first.first.code == 401 && runCatching { CloudAuth.forceRefreshSession(ctx) }.getOrDefault(false)) {
                first = postProxy(ctx, "/api/ai/parse", payload)
            }
            first
        } catch (e: AiQuotaException) {
            return Result.failure(e)
        } catch (e: Exception) {
            return Result.failure(AiQuotaException("network", "连接云端 AI 失败（未扣次数）：${e.message?.take(40) ?: "网络超时"}"))
        }
        val obj = runCatching { JSONObject(resp.body) }.getOrNull()
        if (resp.code == 401 || obj?.optString("code") == "login_required") {
            return Result.failure(AiQuotaException("login_required", "请先登录朝夕账号再使用云端 AI 拆解", q))
        }
        if (obj != null && obj.optBoolean("ok", false)) {
            val items = mapAiItemsJson(obj.optJSONArray("items")?.toString().orEmpty(), todayIso, text)
            val quota = q ?: status(ctx)
            if (items.isEmpty()) return Result.failure(AiQuotaException("empty", "AI 没有拆出可用事项，本地结果已保留", quota))
            return Result.success(items to quota)
        }
        val code = obj?.optString("code")?.ifBlank { "upstream_error" } ?: "network"
        val refunded = obj?.optBoolean("refunded", false) == true
        val defaultMsg = when (code) {
            "quota_exhausted" -> "今日免费 2 次 AI 拆解已用完"
            else -> if (resp.code == 404 || obj == null) "云端 AI 代理尚未上线或响应异常（未扣次数），本地免费拆解与本地 OCR 可正常使用" else "云端 AI 暂时不可用"
        }
        val msg = obj?.optString("message").orEmpty().ifBlank { defaultMsg } +
            (if (refunded && !msgContainsRefund(obj?.optString("message").orEmpty())) "（本次次数已退回）" else "")
        return Result.failure(AiQuotaException(code, msg, q ?: runCatching { status(ctx) }.getOrNull()))
    }

    /** 邮件/通知线索 AI 智能拆解：与「智能拆解」共用每日免费额度池与拆解加油包（失败服务端自动退款）。 */
    suspend fun aiClueParse(ctx: Context, title: String, body: String, todayIso: String): Result<Pair<List<TaskItem>, AiQuota>> {
        val payload = JSONObject().apply {
            put("title", title.take(200)); put("body", body.take(6000)); put("today", todayIso)
        }
        val (resp, q) = try {
            var first = postProxy(ctx, "/api/ai/clue-parse", payload)
            if (first.first.code == 401 && runCatching { CloudAuth.forceRefreshSession(ctx) }.getOrDefault(false)) {
                first = postProxy(ctx, "/api/ai/clue-parse", payload)
            }
            first
        } catch (e: AiQuotaException) {
            return Result.failure(e)
        } catch (e: Exception) {
            return Result.failure(AiQuotaException("network", "连接云端 AI 失败（未扣次数）：${e.message?.take(40) ?: "网络超时"}"))
        }
        val obj = runCatching { JSONObject(resp.body) }.getOrNull()
        if (resp.code == 401 || obj?.optString("code") == "login_required") {
            return Result.failure(AiQuotaException("login_required", "请先登录朝夕账号再使用云端 AI 拆解", q))
        }
        if (obj != null && obj.optBoolean("ok", false)) {
            val items = mapAiItemsJson(obj.optJSONArray("items")?.toString().orEmpty(), todayIso, body)
                .map { it.copy(source = "clue_ai", note = body.replace(Regex("\\s+"), " ").take(120)) }
            val quota = q ?: status(ctx)
            if (items.isEmpty()) return Result.failure(AiQuotaException("empty", "AI 没有拆出可用事项（本次未扣费），已保留本地结果", quota))
            return Result.success(items to quota)
        }
        val code = obj?.optString("code")?.ifBlank { "upstream_error" } ?: "network"
        val refunded = obj?.optBoolean("refunded", false) == true
        val rawMsg = obj?.optString("message").orEmpty()
        val defaultMsg = when (code) {
            "quota_exhausted" -> "今日免费 2 次 AI 拆解已用完，可等明日恢复或到 AI 加油包兑换次数"
            else -> "云端 AI 暂时不可用，已保留本地免费拆解结果"
        }
        val msg = rawMsg.ifBlank { defaultMsg } + (if (refunded && !rawMsg.contains("退回")) "（本次次数已退回）" else "")
        return Result.failure(AiQuotaException(code, msg, q ?: runCatching { status(ctx) }.getOrNull()))
    }

    private fun msgContainsRefund(m: String): Boolean = m.contains("退回")

    /**
     * 低置信 OCR 的 AI 复核。调用方传入原始 OCR 文本与本地计算的置信度（服务端也会二次强制校验 <0.85）。
     * scene: exam / meeting / course。exam 返回 text 为 JSON 字符串（可直接交给 parseExamText）。
     */
    suspend fun verifyOcr(ctx: Context, rawText: String, confidence: Float, scene: String, force: Boolean = false): Result<Pair<String, AiQuota>> {
        val safeText = OcrConfidence.sanitizeForAi(rawText)
        val payload = JSONObject().apply {
            put("rawText", safeText); put("confidence", confidence.toDouble()); put("scene", scene); put("force", force)
        }
        val (resp, q) = try {
            var first = postProxy(ctx, "/api/ai/ocr-verify", payload)
            if (first.first.code == 401 && runCatching { CloudAuth.forceRefreshSession(ctx) }.getOrDefault(false)) {
                first = postProxy(ctx, "/api/ai/ocr-verify", payload)
            }
            first
        } catch (e: AiQuotaException) {
            return Result.failure(e)
        } catch (e: Exception) {
            return Result.failure(AiQuotaException("network", "连接复核服务失败（未扣次数）：${e.message?.take(40) ?: "网络超时"}"))
        }
        val obj = runCatching { JSONObject(resp.body) }.getOrNull()
        if (obj != null && obj.optBoolean("ok", false)) {
            val txt = obj.optString("text", "").trim()
            if (txt.isNotBlank()) return Result.success(txt to (q ?: status(ctx)))
        }
        val code = obj?.optString("code")?.ifBlank { "upstream_error" } ?: "network"
        val refunded = obj?.optBoolean("refunded", false) == true
        val defaultMsg = when (code) {
            "quota_exhausted" -> "本月免费 4 次 OCR 额度已用完（课表整理与复核共用）"
            "login_required" -> "请先登录朝夕账号再使用 AI 复核"
            else -> "AI 复核暂时不可用"
        }
        val rawMsg = obj?.optString("message").orEmpty().ifBlank { defaultMsg }
        val msg = rawMsg + (if (refunded && !rawMsg.contains("退回")) "（本次次数已退回）" else "")
        return Result.failure(AiQuotaException(code, msg, q ?: runCatching { status(ctx) }.getOrNull()))
    }

    /**
     * 课表 AI 整理（与准考证 OCR 复核共用每月 4 次免费 OCR 额度及 OCR 加油包余额；失败服务端自动退回）。
     * 支持 PDF/文件文本、超长图 OCR 文本、拗口口语课表文字，返回结构化课程列表。
     */
    suspend fun aiParseCourses(ctx: Context, rawText: String): Result<Pair<List<com.zhaoxi.app.data.Course>, AiQuota>> {
        val safeText = KbOcr.desensitize(rawText).take(6800)
        if (safeText.trim().length < 2) return Result.failure(AiQuotaException("bad_input", "没有可交给 AI 整理的课表文字"))
        val payload = JSONObject().apply { put("rawText", safeText) }
        val (resp, q) = try {
            var first = postProxy(ctx, "/api/ai/course-parse", payload)
            if (first.first.code == 401 && runCatching { CloudAuth.forceRefreshSession(ctx) }.getOrDefault(false)) {
                first = postProxy(ctx, "/api/ai/course-parse", payload)
            }
            first
        } catch (e: Exception) {
            return Result.failure(AiQuotaException("network", "连接课表 AI 服务失败（未扣次数）：${e.message?.take(40) ?: "网络超时"}"))
        }
        val obj = runCatching { JSONObject(resp.body) }.getOrNull()
        if (obj != null && obj.optBoolean("ok", false)) {
            val courses = KbOcr.parseCourses(obj.optJSONArray("courses")?.toString() ?: obj.optString("text", ""))
            if (courses.isNotEmpty()) return Result.success(courses to (q ?: status(ctx)))
        }
        val code = obj?.optString("code")?.ifBlank { "upstream_error" } ?: "network"
        val refunded = obj?.optBoolean("refunded", false) == true
        val rawMsg = obj?.optString("message").orEmpty().ifBlank {
            when (code) {
                "quota_exhausted" -> "本月免费 4 次 OCR AI 额度已用完，可用激活码加油包或改用本地识别"
                "login_required" -> "请先登录朝夕账号再使用课表 AI 整理"
                else -> "课表 AI 整理暂时不可用"
            }
        }
        val msg = rawMsg + (if (refunded && !rawMsg.contains("退回")) "（本次次数已退回）" else "")
        return Result.failure(AiQuotaException(code, msg, q ?: runCatching { status(ctx) }.getOrNull()))
    }
}
