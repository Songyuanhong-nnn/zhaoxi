package com.zhaoxi.app.focus

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class NoisePreset(val id: String, val zh: String, val en: String, val glyph: String, val descZh: String)

val NOISE_PRESETS: List<NoisePreset> = listOf(
    NoisePreset("rain", "细雨绵绵", "Gentle rain", "🌧", "细密雨点落在屋檐，适合阅读和写作业"),
    NoisePreset("storm", "雷雨远响", "Distant storm", "⛈", "低沉远雷加雨幕，隔绝宿舍与办公室杂音"),
    NoisePreset("ocean", "海浪呼吸", "Ocean waves", "🌊", "每 9 秒一次潮起潮落，适合慢呼吸"),
    NoisePreset("stream", "山涧溪流", "Forest stream", "🏞", "流动的水声与细小气泡，清爽不闷"),
    NoisePreset("wind", "松林风声", "Pine wind", "🍃", "柔和的风穿过树叶，起伏缓慢"),
    NoisePreset("fire", "壁炉篝火", "Fireplace", "🔥", "温暖低频底火配偶发噼啪火星"),
    NoisePreset("cafe", "咖啡馆氛围", "Quiet café", "☕", "压低的环境人声底噪与轻杯碟声"),
    NoisePreset("train", "夜行列车", "Night train", "🚆", "规律的铁轨节奏，催眠但不抢注意力"),
    NoisePreset("night", "夏夜虫鸣", "Summer night", "🌙", "很轻的夜晚虫鸣与草叶声"),
    NoisePreset("white", "纯净白噪", "White noise", "⚪", "均匀全频噪声，屏蔽说话声最明显"),
    NoisePreset("pink", "柔和粉噪", "Pink noise", "🌸", "比白噪柔和，像稳定的自然背景音"),
    NoisePreset("brown", "深棕低频", "Brown noise", "🟤", "低频厚重、类似瀑布远端，适合睡眠")
)

fun noisePresetName(id: String): String = NOISE_PRESETS.firstOrNull { it.id == id }?.zh ?: id

/** 纯 Kotlin 离线合成器：不依赖 Android 类，便于单元测试音色与混音边界。 */
class NoiseDsp(private val rate: Int = 22050, private val seed: Long = System.nanoTime()) {
    private val rng = Random(seed)
    private var b0 = 0.0; private var b1 = 0.0; private var b2 = 0.0
    private var b3 = 0.0; private var b4 = 0.0; private var b5 = 0.0; private var b6 = 0.0
    private var brown = 0.0
    private var lpFast = 0.0; private var lpMid = 0.0; private var lpSlow = 0.0
    private var phase = 0.0
    private var samples = 0L
    private var dropEnv = 0.0
    private var crackEnv = 0.0
    private var murmurEnv = 0.0
    private var murmurFreq = 220.0
    private var thunderEnv = 0.0
    private var nextThunder = 2.0
    private var bubbleEnv = 0.0
    private var bubbleFreq = 500.0

    private fun pink(): Double {
        val w = rng.nextDouble(-1.0, 1.0)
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

    private fun brn(): Double {
        brown = (brown + rng.nextDouble(-1.0, 1.0) * 0.035).coerceIn(-0.85, 0.85)
        return brown * 0.75
    }

    private fun lp(input: Double, alpha: Double, kind: Int): Double {
        when (kind) {
            0 -> { lpFast += alpha * (input - lpFast); return lpFast }
            1 -> { lpMid += alpha * (input - lpMid); return lpMid }
            else -> { lpSlow += alpha * (input - lpSlow); return lpSlow }
        }
    }

    /** 生成单帧 [-0.9, 0.9]；同时勾选多个音色时自动做能量归一化，不削波。 */
    fun nextSample(active: Set<String>, volume: Float): Double {
        if (active.isEmpty()) return 0.0
        val dt = 1.0 / rate
        phase += dt
        val w = rng.nextDouble(-1.0, 1.0)
        val p = pink()
        val br = brn()
        lpFast = lp(w, 0.18, 0)
        lpMid = lp(w, 0.06, 1)
        lpSlow = lp(br, 0.025, 2)
        var sum = 0.0
        var weight = 0.0
        for (id in active) {
            weight += 1.0
            sum += when (id) {
                "rain" -> p * 0.55 + lpFast * 0.16 + w * 0.025
                "storm" -> {
                    nextThunder -= dt
                    if (nextThunder <= 0) { thunderEnv = 1.0; nextThunder = rng.nextDouble(7.0, 16.0) }
                    thunderEnv *= exp(-dt * 0.55)
                    p * 0.42 + lpSlow * (1.2 + thunderEnv * 5.0) * (0.35 + thunderEnv)
                }
                "ocean" -> {
                    val swell = (0.5 + 0.5 * sin(2.0 * PI * phase / 9.0)).let { it * it }
                    (lpMid * 3.2 + lpFast * 0.5) * (0.18 + swell * 0.95) + br * 0.2
                }
                "stream" -> {
                    if (rng.nextDouble() < dt * 22) { bubbleEnv = 0.12; bubbleFreq = rng.nextDouble(380.0, 1050.0) }
                    bubbleEnv *= exp(-dt * 38.0)
                    lpFast * 0.55 + p * 0.35 + sin(2 * PI * bubbleFreq * phase) * bubbleEnv
                }
                "wind" -> {
                    val gust = 0.45 + 0.35 * sin(2 * PI * phase / 13.0) + 0.2 * sin(2 * PI * phase / 5.3)
                    lpMid * 2.6 * gust.coerceIn(0.15, 1.2) + br * 0.15
                }
                "fire" -> {
                    if (rng.nextDouble() < dt * 7.5) crackEnv = rng.nextDouble(0.25, 0.7)
                    crackEnv *= exp(-dt * 65.0)
                    br * 0.42 + crackEnv * rng.nextDouble(-1.0, 1.0) * 0.45 + lpFast * 0.08
                }
                "cafe" -> {
                    if (rng.nextDouble() < dt * 2.2) { murmurEnv = 0.10; murmurFreq = rng.nextDouble(150.0, 310.0) }
                    murmurEnv *= exp(-dt * 3.2)
                    val babble = (sin(2 * PI * murmurFreq * phase) * 0.6 + sin(2 * PI * murmurFreq * 1.37 * phase) * 0.4) * murmurEnv
                    lpMid * 1.3 + babble
                }
                "train" -> {
                    val cyc = phase % 1.4
                    val click1 = if (cyc < 0.09) exp(-cyc * 45) else 0.0
                    val click2 = if (cyc > 0.22 && cyc < 0.31) exp(-(cyc - 0.22) * 45) else 0.0
                    (click1 + click2) * lpFast * 2.4 + br * 0.45
                }
                "night" -> {
                    val cyc = phase % 1.6
                    val pulse = if (cyc < 0.21) (sin(cyc * PI / 0.05).coerceIn(0.0, 1.0)) else 0.0
                    sin(2 * PI * 3450.0 * phase) * pulse * 0.055 + lpMid * 0.35
                }
                "white" -> w * 0.22
                "pink" -> p * 1.15
                "brown" -> br * 1.1
                else -> p
            }
        }
        samples++
        val norm = if (weight > 1.0) 1.0 / sqrt(weight) else 1.0
        return (sum * norm * volume.coerceIn(0f, 1f).toDouble()).coerceIn(-0.92, 0.92)
    }
}
