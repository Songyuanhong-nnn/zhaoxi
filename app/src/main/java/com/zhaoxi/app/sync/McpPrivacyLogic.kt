package com.zhaoxi.app.sync

/**
 * MCP 云端中转敏感参数（sharecode / token 等）默认不外露纯逻辑（JVM 可单测）。
 *
 * 只把 URL 查询参数中的敏感值替换为固定长度掩码「••••••」（连密钥长度都不泄露），保留域名/路径/参数名可读；
 * 同时构造精确的 OffsetMapping 双向索引表，保证 Compose TextField 光标映射永不越界。
 */
object McpPrivacyLogic {
    const val MASK_TOKEN = "••••••"
    private val SECRET_KEYS = setOf("sharecode", "share_code", "token", "access_token", "key", "apikey", "api_key", "password")

    data class MaskMapping(
        val masked: String,
        val originalToMasked: IntArray,
        val maskedToOriginal: IntArray
    )

    fun isSecretKey(key: String): Boolean = key.trim().lowercase() in SECRET_KEYS

    fun maskQuerySecrets(raw: String): String = buildQuerySecretMask(raw).masked

    fun buildQuerySecretMask(raw: String): MaskMapping {
        val sb = StringBuilder()
        // provisional mapping recorded as char segments with (maskedStart, origStart, origLen, maskedLen)
        val segs = ArrayList<IntArray>() // [mStart, oStart, oLen, mLen]
        var i = 0
        val n = raw.length
        while (i < n) {
            val ch = raw[i]
            if (ch == '?' || ch == '&') {
                // copy delimiter and key up to '=' (or next '&'/'#' if no '=')
                val delimPos = i
                sb.append(ch); segs.add(intArrayOf(sb.length - 1, delimPos, 1, 1))
                i++
                val keyStart = i
                while (i < n && raw[i] != '=' && raw[i] != '&' && raw[i] != '#') i++
                val keyStr = raw.substring(keyStart, i)
                if (i > keyStart) {
                    val mStart = sb.length
                    sb.append(raw, keyStart, i)
                    segs.add(intArrayOf(mStart, keyStart, i - keyStart, i - keyStart))
                }
                if (i < n && raw[i] == '=') {
                    val eqPos = i
                    sb.append('='); segs.add(intArrayOf(sb.length - 1, eqPos, 1, 1))
                    i++
                    val valStart = i
                    while (i < n && raw[i] != '&' && raw[i] != '#') i++
                    val valLen = i - valStart
                    if (isSecretKey(keyStr) && valLen > 0) {
                        val mStart = sb.length
                        sb.append(MASK_TOKEN)
                        segs.add(intArrayOf(mStart, valStart, valLen, MASK_TOKEN.length))
                    } else if (valLen > 0) {
                        val mStart = sb.length
                        sb.append(raw, valStart, i)
                        segs.add(intArrayOf(mStart, valStart, valLen, valLen))
                    }
                }
            } else {
                sb.append(ch)
                segs.add(intArrayOf(sb.length - 1, i, 1, 1))
                i++
            }
        }
        val mLen = sb.length
        val o2m = IntArray(n + 1)
        val m2o = IntArray(mLen + 1)
        // fill via segments in original order (segs are appended strictly in ascending original order)
        for (s in segs) {
            val (ms, os, ol, ml) = s
            for (k in 0 until ol) {
                val oi = os + k
                if (oi <= n) o2m[oi] = if (ol > 0) ms + (k * ml / ol).coerceIn(0, ml) else ms
            }
            for (k in 0 until ml) {
                val mi = ms + k
                if (mi < mLen && ol > 0) m2o[mi] = os + (k * ol / ml).coerceIn(0, ol - 1)
            }
        }
        o2m[n] = mLen
        m2o[mLen] = n
        // make monotonic non-decreasing (fill gaps safely)
        for (idx in 1..n) if (o2m[idx] < o2m[idx - 1]) o2m[idx] = o2m[idx - 1]
        for (idx in 1..mLen) if (m2o[idx] < m2o[idx - 1]) m2o[idx] = m2o[idx - 1]
        o2m[n] = mLen
        m2o[mLen] = n
        return MaskMapping(sb.toString(), o2m, m2o)
    }

    /** 对状态栏/banner/异常信息里的敏感查询参数做脱敏，防止 sharecode 在提示文字里外泄。 */
    fun redactForLogOrMessage(msg: String): String {
        if (msg.isBlank()) return msg
        var out = msg
        for (k in SECRET_KEYS) {
            val regex = Regex("(?i)([?&\\s\"']${Regex.escape(k)}=)([^&\\s\"'，。；]+)")
            out = regex.replace(out) { mr -> mr.groupValues[1] + MASK_TOKEN }
        }
        return out
    }
}
