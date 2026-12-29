package com.zhaoxi.app.clue

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.nio.charset.Charset
import java.util.Date
import java.util.Properties
import javax.mail.FetchProfile
import javax.mail.Flags
import javax.mail.Folder
import javax.mail.Message
import javax.mail.Part
import javax.mail.Session
import javax.mail.Store
import javax.mail.internet.MimeBodyPart
import javax.mail.internet.MimeMultipart
import javax.mail.internet.MimeUtility
import javax.mail.search.ComparisonTerm
import javax.mail.search.ReceivedDateTerm

/**
 * 本机直连邮箱 IMAP 正文读取器（仅在用户主动配置邮箱与 IMAP 授权码后工作）。
 * 隐私边界：
 * - IMAP 授权码只保存在本机应用私有 SharedPreferences，绝不上传朝夕云端或任何第三方；
 * - 只以只读模式（Folder.READ_ONLY）拉取最近 3 天内、标题/发件人与通知匹配的邮件正文，不标记已读（BODY.PEEK 语义由 getInputStream 在 READ_ONLY 下保持）；
 * - SSL 证书校验使用系统默认信任库，不跳过证书验证。
 */
object MailImapReader {
    private const val PREFS = "zhaoxi_imap_prefs"

    data class ImapConfig(
        val host: String,
        val port: Int = 993,
        val user: String,
        val authCode: String,
        val enabled: Boolean = true
    )

    fun loadConfig(ctx: Context): ImapConfig? {
        val p = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val host = p.getString("host", "").orEmpty().trim()
        val user = p.getString("user", "").orEmpty().trim()
        val code = p.getString("auth_code", "").orEmpty()
        if (host.isBlank() || user.isBlank() || code.isBlank()) return null
        return ImapConfig(host, p.getInt("port", 993).coerceIn(1, 65535), user, code, p.getBoolean("enabled", true))
    }

    fun saveConfig(ctx: Context, cfg: ImapConfig?) {
        val p = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (cfg == null) { p.edit().clear().apply(); return }
        p.edit()
            .putString("host", cfg.host.trim()).putInt("port", cfg.port)
            .putString("user", cfg.user.trim()).putString("auth_code", cfg.authCode)
            .putBoolean("enabled", cfg.enabled).apply()
    }

    val PRESET_HOSTS = listOf(
        Triple("QQ 邮箱（需先在邮箱设置开启 IMAP 获取授权码）", "imap.qq.com", 993),
        Triple("163 网易邮箱", "imap.163.com", 993),
        Triple("Gmail（需应用专用密码）", "imap.gmail.com", 993),
        Triple("Outlook / Hotmail", "outlook.office365.com", 993)
    )

    private fun decodeHeader(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return runCatching { MimeUtility.decodeText(raw) }.getOrDefault(raw).trim()
    }

    private fun normalizeSubject(s: String): String {
        var t = decodeHeader(s)
        var prev = ""
        while (prev != t) {
            prev = t
            t = t.replace(Regex("""^(?i:re|fw|fwd|回复|答复|转发)\s*[:：]\s*"""), "").trim()
        }
        return t.replace(Regex("\\s+"), "").trim()
    }

    private fun readLimited(ins: InputStream, maxBytes: Int = 512 * 1024): ByteArray {
        val buf = ArrayList<Byte>(minOf(maxBytes, 65536))
        val chunk = ByteArray(8192)
        var total = 0
        while (total < maxBytes) {
            val n = ins.read(chunk, 0, minOf(chunk.size, maxBytes - total))
            if (n <= 0) break
            for (i in 0 until n) buf.add(chunk[i])
            total += n
        }
        return buf.toByteArray()
    }

    private fun decodeBytes(bytes: ByteArray, contentType: String?): String {
        val csName = contentType?.let { Regex("""(?i)charset\s*=\s*"?([^";\s]+)"?""").find(it)?.groupValues?.get(1) }
        val primary = try { Charset.forName(csName ?: "UTF-8") } catch (_: Exception) { Charsets.UTF_8 }
        var text = runCatching { String(bytes, primary) }.getOrDefault("")
        val badCount = text.count { it == '�' }
        if ((csName.isNullOrBlank() || badCount > 4) && badCount > 1) {
            val alt = runCatching { String(bytes, Charset.forName("GB18030")) }.getOrNull()
            if (alt != null && alt.count { it == '�' } < badCount) text = alt
        }
        return text
    }

    private fun extractBodyFromPart(part: Part, depth: Int = 0): Pair<String, String> {
        if (depth > 6) return "" to ""
        return runCatching {
            when {
                part.isMimeType("multipart/*") -> {
                    val mp = part.content as? MimeMultipart
                    val plain = StringBuilder()
                    val html = StringBuilder()
                    if (mp != null) {
                        for (i in 0 until mp.count) {
                            val bp = mp.getBodyPart(i) as? MimeBodyPart ?: continue
                            if (Part.ATTACHMENT.equals(bp.disposition, ignoreCase = true) && !bp.isMimeType("text/plain")) continue
                            val (pTxt, hTxt) = extractBodyFromPart(bp, depth + 1)
                            if (pTxt.isNotBlank()) plain.append(pTxt).append('\n')
                            if (hTxt.isNotBlank()) html.append(hTxt).append('\n')
                        }
                    }
                    plain.toString().trim() to EmailClueHelper.stripHtmlToPlain(html.toString())
                }
                part.isMimeType("text/plain") && !Part.ATTACHMENT.equals(part.disposition, ignoreCase = true) -> {
                    val raw = readLimited(part.inputStream)
                    decodeBytes(raw, part.getHeader("Content-Type")?.firstOrNull()).replace("=\r?\n".toRegex(), "").trim() to ""
                }
                part.isMimeType("text/html") && !Part.ATTACHMENT.equals(part.disposition, ignoreCase = true) -> {
                    "" to EmailClueHelper.stripHtmlToPlain(decodeBytes(readLimited(part.inputStream), part.getHeader("Content-Type")?.firstOrNull()))
                }
                else -> "" to ""
            }
        }.getOrDefault("" to "")
    }

    private fun openStore(cfg: ImapConfig): Store {
        val props = Properties().apply {
            put("mail.store.protocol", "imaps")
            put("mail.imaps.host", cfg.host)
            put("mail.imaps.port", cfg.port.toString())
            put("mail.imaps.ssl.enable", "true")
            put("mail.imaps.connectiontimeout", "8000")
            put("mail.imaps.timeout", "12000")
            put("mail.imaps.writetimeout", "8000")
        }
        val session = Session.getInstance(props)
        session.debug = false
        val st = session.getStore("imaps")
        st.connect(cfg.host, cfg.port, cfg.user, cfg.authCode)
        return st
    }

    /** 测试连接：登录并打开收件箱返回最近 5 封邮件标题列表（不写已读标记）。 */
    suspend fun testConnection(cfg: ImapConfig): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val st = openStore(cfg)
            try {
                val inbox = st.getFolder("INBOX")
                inbox.open(Folder.READ_ONLY)
                try {
                    val start = (inbox.messageCount - 5).coerceAtLeast(1)
                    val out = mutableListOf<String>()
                    for (i in inbox.messageCount downTo start) {
                        if (out.size >= 5) break
                        runCatching { out.add(decodeHeader(inbox.getMessage(i).subject).ifBlank { "(无标题)" }) }
                    }
                    out
                } finally { runCatching { inbox.close(false) } }
            } finally { runCatching { st.close() } }
        }
    }

    /**
     * 按通知中的候选标题与发件人提示拉取匹配邮件的正文。
     * 只扫描最近 3 天的收件箱邮件（最多取最新 60 封头信息），匹配优先级：精确标题 > 去前缀归一标题 > 发件人包含提示。
     */
    suspend fun fetchMatchingBody(cfg: ImapConfig, candidateTitles: List<String>, senderHint: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val st = openStore(cfg)
            try {
                val inbox = st.getFolder("INBOX")
                inbox.open(Folder.READ_ONLY)
                try {
                    val since = Date(System.currentTimeMillis() - 3L * 24 * 3600 * 1000)
                    val found = inbox.search(ReceivedDateTerm(ComparisonTerm.GE, since))
                    if (found.isEmpty()) return@withContext null
                    val recent = found.takeLast(60).toTypedArray()
                    val fp = FetchProfile().apply {
                        add(FetchProfile.Item.ENVELOPE)
                    }
                    inbox.fetch(recent, fp)
                    val cleanCandidates = candidateTitles.map { normalizeSubject(it) }.filter { it.length >= 2 }
                    val senderNeedle = senderHint.trim().lowercase().take(30)

                    var bestScore = 0
                    var bestMsg: Message? = null
                    for (m in recent) {
                        val subjRaw = runCatching { m.subject }.getOrNull().orEmpty()
                        val subjNorm = normalizeSubject(subjRaw)
                        val fromStr = runCatching { m.from?.joinToString(" ") { it.toString() } }.getOrNull().orEmpty().lowercase()
                        var score = 0
                        for (c in cleanCandidates) {
                            if (subjNorm == c) score = maxOf(score, 100)
                            else if (subjNorm.length >= 4 && (subjNorm.contains(c) || c.contains(subjNorm))) score = maxOf(score, 70)
                        }
                        if (score == 0 && senderNeedle.isNotBlank() && senderNeedle.length >= 4 && fromStr.contains(senderNeedle) && !isObviousNonMailBulk(subjRaw)) {
                            // 发件人匹配时，若标题里包含「通知/出来玩」等对应词也加分
                            score = 40
                        }
                        if (score > bestScore) {
                            bestScore = score
                            bestMsg = m
                        }
                    }
                    val target = bestMsg ?: return@withContext null
                    val (plain, htmlText) = extractBodyFromPart(target)
                    (plain.ifBlank { htmlText }).replace(Regex("\\n{3,}"), "\n\n").trim().take(8000).ifBlank { null }
                } finally { runCatching { inbox.close(false) } }
            } finally { runCatching { st.close() } }
        }.getOrNull()
    }

    private fun isObviousNonMailBulk(subject: String): Boolean =
        Regex("优惠|促销|秒杀|折扣|广告|促销邮件|退订").containsMatchIn(subject)
}
