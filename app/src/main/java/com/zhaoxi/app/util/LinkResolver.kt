package com.zhaoxi.app.util

import java.io.ByteArrayOutputStream

/**
 * 内部资源标识还原工具（自研多层组合编码的还原端；静态配置只存放编码后的串，源码与界面均不出现真实地址）。
 * 组合配方细节不在源码注释中标注，密钥由多段独立整数种子在运行时合成。
 */
object LinkResolver {
    private val P1 = intArrayOf(119, 128, 231, 11, 213, 140, 239, 118, 40, 194, 58, 49, 117, 28, 35, 157)
    private val P2 = intArrayOf(55, 12, 135, 107, 48, 21, 243, 10, 199, 57, 61, 245, 218, 150, 116, 6)
    private val P3 = intArrayOf(119, 99, 86, 179, 217, 100, 96, 26, 4, 124, 163, 174, 68, 242, 10, 219)
    private const val TBL = "IxWeMEdrosuJtz05PhaANT6cvZSnOl_8X-DVqLm2GpF7ywbUQR34jgiB9CK1kYHf"

    private val key64: IntArray by lazy {
        IntArray(64) { i ->
            val a = P1[i % 16] * (i + 3)
            val b = P2[(i * 3 + 1) % 16] * 7
            val c = P3[(i * 5 + 2) % 16] * (i + 11)
            ((a xor b xor c) + i * 17) and 0xFF
        }
    }

    private val invBox: IntArray by lazy {
        val box = IntArray(256) { it }
        for (i in 255 downTo 1) {
            val j = (key64[i % 64] * (i + 1) + (key64[(i * 3 + 7) % 64] shl 1)) % (i + 1)
            val t = box[i]; box[i] = box[j]; box[j] = t
        }
        val inv = IntArray(256)
        for (i in 0 until 256) inv[box[i]] = i
        inv
    }

    private val invTbl: IntArray by lazy {
        val m = IntArray(256) { -1 }
        for (i in TBL.indices) m[TBL[i].code] = i
        m
    }

    private fun dec6(s: String): IntArray {
        val vals = IntArray(s.length) { idx ->
            val c = s[idx].code
            val v = if (c < 256) invTbl[c] else -1
            if (v < 0) throw IllegalArgumentException("bad code")
            v
        }
        val out = ArrayList<Int>(vals.size * 3 / 4 + 4)
        var i = 0
        val n = vals.size
        while (i + 4 <= n) {
            val v = (vals[i] shl 18) or (vals[i + 1] shl 12) or (vals[i + 2] shl 6) or vals[i + 3]
            out.add((v shr 16) and 0xFF); out.add((v shr 8) and 0xFF); out.add(v and 0xFF)
            i += 4
        }
        val rem = n - i
        if (rem == 3) {
            val v = (vals[i] shl 18) or (vals[i + 1] shl 12) or (vals[i + 2] shl 6)
            out.add((v shr 16) and 0xFF); out.add((v shr 8) and 0xFF)
        } else if (rem == 2) {
            val v = (vals[i] shl 18) or (vals[i + 1] shl 12)
            out.add((v shr 16) and 0xFF)
        } else if (rem != 0) throw IllegalArgumentException("bad len")
        return out.toIntArray()
    }

    fun open(token: String): String {
        if (token.isBlank()) return ""
        val cRot = dec6(token)
        val c = IntArray(cRot.size)
        for (i in cRot.indices) {
            val sh = (i % 5) + 1
            c[i] = ((cRot[i] ushr sh) or (cRot[i] shl (8 - sh))) and 0xFF
        }
        val y = IntArray(c.size)
        var prev = key64[5]
        for (i in c.indices) {
            y[i] = (c[i] xor key64[i % 64] xor prev) and 0xFF
            prev = c[i]
        }
        val x = IntArray(y.size)
        var pos = 0
        var blk = 0
        val ws = intArrayOf(7, 11, 13)
        val st = intArrayOf(2, 3, 5)
        while (pos < y.size) {
            val w = ws[blk % 3]
            val step = st[blk % 3]
            if (pos + w <= y.size) {
                for (j in 0 until w) x[pos + j] = y[pos + (j * step + blk) % w]
                pos += w
                blk++
            } else {
                for (k in pos until y.size) x[k] = y[k]
                break
            }
        }
        val inv = invBox
        val raw = IntArray(x.size)
        for (i in x.indices) {
            val b1 = (x[i] - key64[(i * 7) % 64] - ((i * 13) and 0xFF)) and 0xFF
            raw[i] = inv[b1]
        }
        if (raw.size < 4 || raw[0] != 0x5A || raw[1] != 0xC3) return ""
        val len = ((raw[2] shl 8) or raw[3]) and 0xFFFF
        if (4 + len > raw.size) return ""
        val bs = ByteArray(len) { raw[4 + it].toByte() }
        return String(bs, Charsets.UTF_8)
    }
}

/** 静态编码串索引（运行时经 LinkResolver.open 还原，明文不落入源码或字符串资源表）。 */
object VaultTokens {
    const val A1 = "-ffvTIAhYa8Zl7nTl3SDR5MdTnSFdrOu435hxsPX52SoKe-u7jSH8Ke1gBCbt9PlzD2p6as0Tmzr9f-LpLdI7pBG9wjaSw8n"
    const val B1 = "-ffvTIAhFsiy2xDo4TzoSF3koEQMhOgfsvitUbruqWy32lJqkU4JLPKmnPbM2lm2PKQxei2GdQ8FNGw-VAxW8zY_Srrcj3fg7HKckErZ5P"
    const val B2 = "-ffvTIAh1NQ5ijXGI2NMp_oXIZSCmlIO94vmzDnLaVb0UnYCyqH9j7BE99Cko3NSz2ehNgrXg_bxnVApkdSay2Qez_bPdJNRJGiyndQimbFLfTygfhE3JGLGNbNtzWAHcGq"
    const val C1 = "-ffvTIAhH4U-x7rnSR1aQfkSnOSwEmy3U3A8duRP0cDNjM-zGTFdeK8g3jv_zoGxeqQUNR1joC2cDcPu1F8K6Fi4hWL2ypvBnh0T0fv"
    const val D1 = "-ffvTIAhExb--URxnI8X-X1C9mxjmu52e-t39BhxifgFPRjPf51nhUPFQLhuzxLDFkYWf9Axc-yThflxR38JlKJd-P"
}
