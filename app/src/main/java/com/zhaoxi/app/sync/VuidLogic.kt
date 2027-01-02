package com.zhaoxi.app.sync

import java.security.MessageDigest

/**
 * 虚拟 ID（VUID）与出端隐私脱敏纯逻辑（学小米虚拟标识思路）：
 * - 每个用户分配一个与真实姓名、邮箱、手机号、学号完全无关的随机虚拟标识 vuid；
 * - 云端同步资料与调用云端 API 大模型时只携带 vuid 作为用户标识；大模型输入文本先做 PII 脱敏。
 */
object VuidLogic {
    private const val ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789" // 去掉易混淆字符

    /** 由 32 字节安全随机数生成形如 zxu_xxxxxxxxxxxxxx 的虚拟 ID（不编码任何用户真实信息）。 */
    fun fromRandomBytes(bytes: ByteArray): String {
        require(bytes.size >= 16) { "random bytes too short" }
        val sb = StringBuilder("zxu_")
        for (i in 0 until 16) {
            val v = bytes[i].toInt() and 0xFF
            sb.append(ALPHABET[v % ALPHABET.length])
        }
        return sb.toString()
    }

    fun isValidVuid(v: String?): Boolean =
        v != null && Regex("^zxu_[a-z2-9]{16}$").matches(v)

    fun shortDisplay(v: String): String =
        if (v.length > 10) v.take(8) + "…" + v.takeLast(3) else v

    fun maskEmail(email: String): String {
        val at = email.indexOf('@')
        if (at <= 0) return if (email.isBlank()) "" else "***"
        val local = email.substring(0, at)
        val domain = email.substring(at + 1)
        val keep = local.take(2)
        return "${keep}***@$domain"
    }

    /**
     * 上送云端大模型前脱敏：手机号、邮箱、长学号/证件号及用户自填昵称统一替换为占位符。
     * 保留日程语义所需的时间、课程、物品与动作词，不影响拆解质量。
     */
    fun redactForCloud(raw: String, userName: String = ""): String {
        var s = raw
        s = s.replace(Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"), "<邮箱>")
        s = s.replace(Regex("(?<![0-9])1[3-9]\\d{9}(?![0-9])"), "<手机号>")
        s = s.replace(Regex("(?<![0-9])\\d{11,18}(?![0-9])"), "<证件或学号>")
        s = s.replace(Regex("学号[:：是为\\s]*\\d{5,12}"), "学号<已隐藏>")
        val name = userName.trim()
        if (name.length >= 2 && name !in setOf("同学", "星际旅客", "用户", "朋友")) {
            s = s.replace(name, "<用户>")
        }
        return s
    }

    /** 不可逆短摘要（用于本地诊断比对，不反推原文）。 */
    fun shortHash(text: String): String {
        val d = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return d.take(6).joinToString("") { "%02x".format(it) }
    }
}
