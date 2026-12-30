package com.zhaoxi.app.focus

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class NoisePreset(val id: String, val zh: String, val en: String, val glyph: String, val descZh: String)

/** 音色元数据：播放端全部使用真实录音片段（white 为 CC0 电视雪花白噪，其余为用户自备导入素材，详见 assets/noise_sources.json），不再程序合成。 */
val NOISE_PRESETS: List<NoisePreset> = listOf(
    NoisePreset("rain", "细雨绵绵", "Gentle rain", "🌧", "3 段真实细雨录音随机交叉淡化，雨声均匀绵密"),
    NoisePreset("storm", "雷雨远响", "Distant storm", "⛈", "3 段真实雨夜远雷录音，峰值限幅压制惊雷不刺耳"),
    NoisePreset("ocean", "海浪呼吸", "Ocean waves", "🌊", "3 段立体声真实海浪潮声随机轮换，潮起潮落自然"),
    NoisePreset("stream", "山涧溪流", "Mountain stream", "🏞", "3 段真实山泉与林间小溪录音随机交叉淡化"),
    NoisePreset("wind", "林间风声", "Woodland breeze", "🍃", "3 段真实森林环境录音，微风拂叶鸟鸣悠远"),
    NoisePreset("fire", "壁炉篝火", "Fireplace", "🔥", "3 段真实木柴篝火录音随机切换，温暖噼啪声"),
    NoisePreset("cafe", "咖啡馆氛围", "Quiet café", "☕", "3 段真实咖啡馆与安静室内环境录音，柔和人声底噪"),
    NoisePreset("train", "车站候车", "Railway station", "🚉", "3 段真实火车站台环境录音随机交叉淡化"),
    NoisePreset("night", "夏夜虫鸣", "Summer night", "🌙", "3 段真实蟋蟀与田野夜晚虫鸣录音随机切换"),
    NoisePreset("white", "电视雪花白噪", "TV static white", "📺", "真实电视无信号雪花屏白噪原声，全频均匀循环"),
    NoisePreset("pink", "风扇白噪", "Fan white noise", "🌀", "3 段真实风扇运转录音随机交叉淡化，近似柔和粉噪"),
    NoisePreset("brown", "自习室底噪", "Study roomtone", "📖", "3 段真实房间底噪录音，低干扰室内环境背景音"),
    NoisePreset("asmr", "解压敲击", "Tapping ASMR", "🫧", "3 段真实轻敲与解压触发音随机拼接过渡，温柔解压")
)

fun noisePresetName(id: String): String = NOISE_PRESETS.firstOrNull { it.id == id }?.zh ?: id

/** 状态可变滤波器（每个音色独立持有实例，多音色混音不串滤波状态）。 */
private class Svf {
    var lp = 0.0
    var bp = 0.0
    fun step(x: Double, cutoffHz: Double, rate: Int, damping: Double = 0.5): Double {
        val f = (2.0 * sin(PI * cutoffHz.coerceIn(40.0, rate * 0.42) / rate)).coerceIn(0.01, 0.65)
        val hp = x - lp - damping * bp
        bp += f * hp
        lp += f * bp
        return lp
    }
    fun highPass(x: Double, cutoffHz: Double, rate: Int, damping: Double = 0.5): Double {
        val lpOut = step(x, cutoffHz, rate, damping)
        return x - lpOut - damping * bp
    }
}

class NoiseDsp(private val rate: Int = 22050, private val seed: Long = System.nanoTime()) {
    private val rng = Random(seed)
    private var b0 = 0.0; private var b1 = 0.0; private var b2 = 0.0
    private var b3 = 0.0; private var b4 = 0.0; private var b5 = 0.0; private var b6 = 0.0
    private var brown = 0.0

    private val rainLp = Svf()
    private val stormThunderLp = Svf()
    private val oceanLowLp = Svf()
    private val oceanFoamSvf = Svf()
    private val streamSvf = Svf()
    private val windSvf = Svf()
    private val fireLow = Svf()
    private val cafeV1 = Svf()
    private val cafeV2 = Svf()
    private val cafeV3 = Svf()
    private val trainLow = Svf()

    private var phase = 0.0
    private var thunderEnv = 0.0
    private var nextThunder = 2.5
    private var bubbleEnv = 0.0
    private var bubbleFreq = 650.0
    private var crackEnv = 0.0
    private var crackDecay = 90.0

    private var syl1 = 0.0; private var syl2 = 0.0; private var syl3 = 0.0
    private var sylTimer = 0.0
    private var clinkEnv = 0.0
    private var nextClink = 3.0

    private fun pink(w: Double): Double {
        b0 = 0.99886 * b0 + w * 0.0555179
        b1 = 0.99332 * b1 + w * 0.0750759
        b2 = 0.96900 * b2 + w * 0.1538520
        b3 = 0.86650 * b3 + w * 0.3104856
        b4 = 0.55000 * b4 + w * 0.5329522
        b5 = -0.7616 * b5 - w * 0.0168980
        val p = b0 + b1 + b2 + b3 + b4 + b5 + b6 + w * 0.5362
        b6 = w * 0.115926
        return p * 0.11
    }

    private fun brn(w: Double): Double {
        brown = (brown + w * 0.035).coerceIn(-0.9, 0.9)
        return brown * 0.8
    }

    private fun rainLayer(w: Double, p: Double, scale: Double): Double {
        val hp = rainLp.highPass(w, 1400.0, rate, 0.7) * 0.24 + (w - rainLp.lp) * 0.12
        val drop = if (rng.nextDouble() < 0.0012) rng.nextDouble(-0.25, 0.25) else 0.0
        return (hp + p * 0.22 + drop) * scale
    }

    fun nextSample(active: Set<String>, volume: Float): Double {
        if (active.isEmpty()) return 0.0
        val dt = 1.0 / rate
        phase += dt
        val w = rng.nextDouble(-1.0, 1.0)
        val p = pink(w)
        val br = brn(w)
        var sum = 0.0
        var weight = 0.0

        for (id in active) {
            weight += 1.0
            val v = when (id) {
                "rain" -> rainLayer(w, p, 1.0)
                "storm" -> {
                    nextThunder -= dt
                    if (nextThunder <= 0) { thunderEnv = 1.0; nextThunder = rng.nextDouble(7.0, 15.0) }
                    thunderEnv *= exp(-dt * 0.42)
                    val rumble = stormThunderLp.step(br * 1.8 + w * 0.12, 130.0, rate, 0.8) * (0.35 + thunderEnv * 2.6)
                    rainLayer(w, p, 0.85) * 0.8 + rumble
                }
                "ocean" -> {
                    val cyc = (phase % 9.0) / 9.0
                    val swell = sin(PI * cyc).let { it * it }
                    val foam = sin(PI * ((cyc + 0.12) % 1.0)).let { it * it * it }
                    val lowSurge = oceanLowLp.step(p * 2.0 + br, 420.0, rate, 0.7) * (0.4 + swell * 1.6)
                    val foamHiss = oceanFoamSvf.highPass(w, 1200.0, rate, 0.7) * foam * 0.22
                    lowSurge + foamHiss
                }
                "stream" -> {
                    if (rng.nextDouble() < dt * 28) { bubbleEnv = 0.16; bubbleFreq = rng.nextDouble(480.0, 1450.0) }
                    bubbleEnv *= exp(-dt * 42.0)
                    val water = streamSvf.step(w, 1350.0 + 250.0 * sin(2 * PI * phase / 3.0), rate, 0.45) * 0.65
                    water + sin(2 * PI * bubbleFreq * phase) * bubbleEnv + p * 0.18
                }
                "wind" -> {
                    val gust = (0.5 + 0.32 * sin(2 * PI * phase / 11.0) + 0.18 * sin(2 * PI * phase / 4.3)).coerceIn(0.12, 1.0)
                    val center = 380.0 + 360.0 * gust
                    windSvf.step(w, center, rate, 0.22) * 1.9 * gust
                }
                "fire" -> {
                    if (rng.nextDouble() < dt * 14) { crackEnv = rng.nextDouble(0.3, 0.95); crackDecay = rng.nextDouble(65.0, 160.0) }
                    crackEnv *= exp(-dt * crackDecay)
                    fireLow.step(br, 220.0, rate, 0.9) * 0.9 + crackEnv * w * 0.55 + p * 0.08
                }
                "cafe" -> {
                    sylTimer -= dt
                    if (sylTimer <= 0) {
                        sylTimer = rng.nextDouble(0.10, 0.26)
                        syl1 = if (rng.nextDouble() < 0.72) rng.nextDouble(0.35, 1.0) else 0.05
                        syl2 = if (rng.nextDouble() < 0.65) rng.nextDouble(0.25, 0.85) else 0.04
                        syl3 = if (rng.nextDouble() < 0.45) rng.nextDouble(0.15, 0.6) else 0.02
                    }
                    val v1 = cafeV1.step(p, 380.0 + 60.0 * sin(2 * PI * phase / 1.7), rate, 0.35) * syl1 * 3.2
                    val v2 = cafeV2.step(p, 900.0, rate, 0.4) * syl2 * 3.8
                    val v3 = cafeV3.step(p, 1650.0, rate, 0.45) * syl3 * 4.2
                    nextClink -= dt
                    if (nextClink <= 0) { clinkEnv = 0.06; nextClink = rng.nextDouble(4.0, 11.0) }
                    clinkEnv *= exp(-dt * 18.0)
                    val cup = (sin(2 * PI * 2650.0 * phase) * 0.7 + sin(2 * PI * 4120.0 * phase) * 0.3) * clinkEnv
                    (v1 + v2 + v3) * 0.5 + cup
                }
                "train" -> {
                    val cyc = phase % 1.32
                    val thump1 = if (cyc < 0.11) exp(-cyc * 38.0) else 0.0
                    val thump2 = if (cyc in 0.15..0.26) exp(-(cyc - 0.15) * 38.0) else 0.0
                    val thump3 = if (cyc in 0.66..0.77) exp(-(cyc - 0.66) * 38.0) else 0.0
                    val thump4 = if (cyc in 0.81..0.92) exp(-(cyc - 0.81) * 38.0) else 0.0
                    val impact = thump1 * 1.1 + thump2 * 0.85 + thump3 * 1.05 + thump4 * 0.8
                    val boom = sin(2 * PI * 82.0 * phase) * impact * 0.38 + trainLow.step(w, 260.0, rate, 0.7) * impact * 2.2
                    (boom + trainLow.lp * 0.7).coerceIn(-0.9, 0.9)
                }
                "night" -> {
                    val cyc = phase % 0.98
                    var env = 0.0
                    for (k in 0 until 4) {
                        val start = k * 0.042
                        if (cyc >= start && cyc < start + 0.021) {
                            env = sin(PI * ((cyc - start) / 0.021))
                        }
                    }
                    sin(2 * PI * 4350.0 * phase) * env * 0.18 + p * 0.06
                }
                "white" -> w * 0.22
                "pink" -> p * 1.15
                "brown" -> br * 1.1
                else -> p
            }
            sum += v
        }
        val norm = if (weight > 1.0) 1.0 / sqrt(weight) else 1.0
        return (sum * norm * volume.coerceIn(0f, 1f).toDouble()).coerceIn(-0.92, 0.92)
    }
}
