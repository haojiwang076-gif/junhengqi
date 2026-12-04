package com.asmr.player.data.settings

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * 参数均衡器的滤波器类型。滤波器系数按 RBJ《Audio EQ Cookbook》设计，
 * 高通/低通的多阶斜率用 Butterworth 级联实现（与 REW、Equalizer APO、JamesDSP 等常见参数均衡一致）。
 */
enum class ParametricFilterType(val usesGain: Boolean, val usesQ: Boolean, val usesSlope: Boolean) {
    /** 峰值（钟形） */
    Peak(usesGain = true, usesQ = true, usesSlope = false),
    /** 低架 */
    LowShelf(usesGain = true, usesQ = true, usesSlope = false),
    /** 高架 */
    HighShelf(usesGain = true, usesQ = true, usesSlope = false),
    /** 低切（高通） */
    LowCut(usesGain = false, usesQ = true, usesSlope = true),
    /** 高切（低通） */
    HighCut(usesGain = false, usesQ = true, usesSlope = true),
    /** 陷波 */
    Notch(usesGain = false, usesQ = true, usesSlope = false),
    /** 带通 */
    BandPass(usesGain = false, usesQ = true, usesSlope = false),
    /** 全通（只改相位） */
    AllPass(usesGain = false, usesQ = true, usesSlope = false);

    companion object {
        fun fromName(name: String?): ParametricFilterType = entries.firstOrNull { it.name == name } ?: Peak
    }
}

/** 作用的声道 */
enum class ParametricChannel {
    Both, Left, Right;

    companion object {
        fun fromName(name: String?): ParametricChannel = entries.firstOrNull { it.name == name } ?: Both
    }
}

/**
 * 参数均衡的一个频段。type/channel 用字符串保存，方便 JSON 兼容。
 *
 * @param slopeDbPerOct 仅低切/高切使用：6、12、18、24、36、48 dB/oct
 */
data class ParametricEqBand(
    val enabled: Boolean = true,
    val type: String = ParametricFilterType.Peak.name,
    val frequencyHz: Float = 1000f,
    val gainDb: Float = 0f,
    val q: Float = ParametricEq.DEFAULT_Q,
    val slopeDbPerOct: Int = 12,
    val channel: String = ParametricChannel.Both.name,
) {
    val filterType: ParametricFilterType get() = ParametricFilterType.fromName(type)
    val channelTarget: ParametricChannel get() = ParametricChannel.fromName(channel)

    fun sanitized(): ParametricEqBand = copy(
        type = ParametricFilterType.fromName(type).name,
        frequencyHz = (if (frequencyHz.isFinite()) frequencyHz else 1000f)
            .coerceIn(ParametricEq.MIN_FREQ_HZ, ParametricEq.MAX_FREQ_HZ),
        gainDb = (if (gainDb.isFinite()) gainDb else 0f).coerceIn(ParametricEq.MIN_GAIN_DB, ParametricEq.MAX_GAIN_DB),
        q = (if (q.isFinite()) q else ParametricEq.DEFAULT_Q).coerceIn(ParametricEq.MIN_Q, ParametricEq.MAX_Q),
        slopeDbPerOct = ParametricEq.SLOPES.minByOrNull { abs(it - slopeDbPerOct) } ?: 12,
        channel = ParametricChannel.fromName(channel).name,
    )
}

/** 一节二阶滤波器（biquad）的系数，已按 a0 归一化。 */
data class Biquad(
    val b0: Double,
    val b1: Double,
    val b2: Double,
    val a1: Double,
    val a2: Double,
) {
    /** 在频率 f（Hz）处的幅度响应（dB）。 */
    fun magnitudeDb(frequencyHz: Double, sampleRate: Double): Double {
        val w = 2.0 * PI * frequencyHz / sampleRate
        val cos1 = cos(w); val sin1 = sin(w)
        val cos2 = cos(2 * w); val sin2 = sin(2 * w)
        val numRe = b0 + b1 * cos1 + b2 * cos2
        val numIm = -(b1 * sin1 + b2 * sin2)
        val denRe = 1.0 + a1 * cos1 + a2 * cos2
        val denIm = -(a1 * sin1 + a2 * sin2)
        val num = numRe * numRe + numIm * numIm
        val den = max(denRe * denRe + denIm * denIm, 1e-30)
        return 10.0 * log10(max(num / den, 1e-30))
    }

    companion object {
        val Identity = Biquad(1.0, 0.0, 0.0, 0.0, 0.0)
    }
}

object ParametricEq {
    const val MIN_FREQ_HZ = 10f
    const val MAX_FREQ_HZ = 22000f
    const val MIN_GAIN_DB = -24f
    const val MAX_GAIN_DB = 24f
    const val MIN_Q = 0.1f
    const val MAX_Q = 30f
    const val DEFAULT_Q = 1.41f // 约 1 个倍频程带宽
    const val MIN_PREAMP_DB = -24f
    const val MAX_PREAMP_DB = 12f
    const val MAX_BANDS = 20
    val SLOPES = listOf(6, 12, 18, 24, 36, 48)

    /** 旧版 10 段图示均衡的中心频率。 */
    val LEGACY_CENTERS_HZ = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)

    private val gson = Gson()

    /** 旧版 10 段增益（单位 0.01 dB）转为参数均衡频段，Q=1.41 与旧版 1 倍频程带宽一致。 */
    fun fromLegacyLevels(levels: List<Int>): List<ParametricEqBand> =
        LEGACY_CENTERS_HZ.mapIndexed { i, f ->
            ParametricEqBand(frequencyHz = f, gainDb = (levels.getOrNull(i) ?: 0) / 100f, q = DEFAULT_Q)
        }

    fun encode(bands: List<ParametricEqBand>): String = gson.toJson(bands)

    fun decode(json: String?): List<ParametricEqBand> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val type = object : TypeToken<List<ParametricEqBand?>>() {}.type
            val raw: List<ParametricEqBand?> = gson.fromJson(json, type) ?: emptyList()
            // Gson 不走 Kotlin 默认值，缺字段时为 null/0，这里统一修正
            raw.filterNotNull().map { b ->
                @Suppress("SENSELESS_COMPARISON")
                ParametricEqBand(
                    enabled = b.enabled,
                    type = if (b.type == null) ParametricFilterType.Peak.name else b.type,
                    frequencyHz = if (b.frequencyHz == 0f) 1000f else b.frequencyHz,
                    gainDb = b.gainDb,
                    q = if (b.q == 0f) DEFAULT_Q else b.q,
                    slopeDbPerOct = if (b.slopeDbPerOct == 0) 12 else b.slopeDbPerOct,
                    channel = if (b.channel == null) ParametricChannel.Both.name else b.channel,
                ).sanitized()
            }.take(MAX_BANDS)
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** 设计一个频段对应的 biquad 级联（低切/高切多阶时会有多节）。 */
    fun design(band: ParametricEqBand, sampleRate: Int): List<Biquad> {
        if (sampleRate <= 0) return emptyList()
        val b = band.sanitized()
        val fs = sampleRate.toDouble()
        val f0 = b.frequencyHz.toDouble().coerceIn(MIN_FREQ_HZ.toDouble(), fs * 0.49)
        val q = b.q.toDouble()
        val gain = b.gainDb.toDouble()
        return when (b.filterType) {
            ParametricFilterType.Peak -> if (abs(gain) < 0.01) emptyList() else listOf(peak(f0, q, gain, fs))
            ParametricFilterType.LowShelf -> if (abs(gain) < 0.01) emptyList() else listOf(lowShelf(f0, q, gain, fs))
            ParametricFilterType.HighShelf -> if (abs(gain) < 0.01) emptyList() else listOf(highShelf(f0, q, gain, fs))
            ParametricFilterType.LowCut -> cut(f0, q, b.slopeDbPerOct, fs, highPass = true)
            ParametricFilterType.HighCut -> cut(f0, q, b.slopeDbPerOct, fs, highPass = false)
            ParametricFilterType.Notch -> listOf(notch(f0, q, fs))
            ParametricFilterType.BandPass -> listOf(bandPass(f0, q, fs))
            ParametricFilterType.AllPass -> listOf(allPass(f0, q, fs))
        }
    }

    internal fun designAtStrength(band: ParametricEqBand, sampleRate: Int, strength: Float): List<Biquad> {
        if (strength == 0f) return emptyList()
        if (band.filterType.usesGain) return design(band.copy(gainDb = band.gainDb * strength), sampleRate)
        val filters = design(band, sampleRate)
        if (strength >= 1f) return filters
        // Interpolate each stage's output with dry signal while retaining its poles.
        val dry = 1.0 - strength
        return filters.map { filter ->
            filter.copy(
                b0 = dry + strength * filter.b0,
                b1 = dry * filter.a1 + strength * filter.b1,
                b2 = dry * filter.a2 + strength * filter.b2
            )
        }
    }

    internal fun preampAtStrength(
        bands: List<ParametricEqBand>,
        preampDb: Float,
        strength: Float,
        sampleRate: Int
    ): Float {
        if (strength == 0f) return 0f
        if (strength == 1f) return preampDb
        var peak = 0.0
        val topFrequency = minOf(20_000.0, sampleRate * 0.49)
        for (channel in listOf(ParametricChannel.Left, ParametricChannel.Right)) {
            val filters = bands.filter {
                it.enabled && (it.channelTarget == ParametricChannel.Both || it.channelTarget == channel)
            }.flatMap { designAtStrength(it, sampleRate, strength) }
            for (step in 0..240) {
                val frequency = 20 * (topFrequency / 20).pow(step / 240.0)
                peak = max(peak, filters.sumOf { it.magnitudeDb(frequency, sampleRate.toDouble()) })
            }
        }
        return minOf(preampDb * strength, -peak.toFloat())
    }

    /** 整体频响（dB），包括前级增益；只算左声道或作用于两个声道的频段时 channel 传 Left。 */
    fun responseDb(
        bands: List<ParametricEqBand>,
        preampDb: Float,
        frequencyHz: Double,
        sampleRate: Int = 48_000,
        channel: ParametricChannel = ParametricChannel.Left,
    ): Double {
        var total = preampDb.toDouble()
        for (band in bands) {
            if (!band.enabled) continue
            val target = band.channelTarget
            if (target != ParametricChannel.Both && target != channel) continue
            for (bq in design(band, sampleRate)) total += bq.magnitudeDb(frequencyHz, sampleRate.toDouble())
        }
        return total
    }

    /** 自动前级：让左右声道里最高的峰值不超过 0 dB。 */
    fun autoPreampDb(bands: List<ParametricEqBand>, sampleRate: Int = 48_000): Float {
        var peak = Double.NEGATIVE_INFINITY
        val steps = 240
        for (ch in listOf(ParametricChannel.Left, ParametricChannel.Right)) {
            for (i in 0..steps) {
                val f = 20.0 * (20000.0 / 20.0).pow(i / steps.toDouble())
                peak = max(peak, responseDb(bands, 0f, f, sampleRate, ch))
            }
        }
        return (-max(peak, 0.0)).toFloat().coerceIn(MIN_PREAMP_DB, 0f)
    }

    // ---------------- RBJ Audio EQ Cookbook ----------------

    private fun normalize(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double): Biquad {
        if (abs(a0) < 1e-12) return Biquad.Identity
        return Biquad(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }

    private fun peak(f0: Double, q: Double, gainDb: Double, fs: Double): Biquad {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2 * PI * f0 / fs
        val alpha = sin(w0) / (2 * q)
        val c = cos(w0)
        return normalize(1 + alpha * a, -2 * c, 1 - alpha * a, 1 + alpha / a, -2 * c, 1 - alpha / a)
    }

    private fun lowShelf(f0: Double, q: Double, gainDb: Double, fs: Double): Biquad {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2 * PI * f0 / fs
        val alpha = sin(w0) / (2 * q)
        val c = cos(w0)
        val sa = 2 * sqrt(a) * alpha
        return normalize(
            a * ((a + 1) - (a - 1) * c + sa),
            2 * a * ((a - 1) - (a + 1) * c),
            a * ((a + 1) - (a - 1) * c - sa),
            (a + 1) + (a - 1) * c + sa,
            -2 * ((a - 1) + (a + 1) * c),
            (a + 1) + (a - 1) * c - sa,
        )
    }

    private fun highShelf(f0: Double, q: Double, gainDb: Double, fs: Double): Biquad {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2 * PI * f0 / fs
        val alpha = sin(w0) / (2 * q)
        val c = cos(w0)
        val sa = 2 * sqrt(a) * alpha
        return normalize(
            a * ((a + 1) + (a - 1) * c + sa),
            -2 * a * ((a - 1) + (a + 1) * c),
            a * ((a + 1) + (a - 1) * c - sa),
            (a + 1) - (a - 1) * c + sa,
            2 * ((a - 1) - (a + 1) * c),
            (a + 1) - (a - 1) * c - sa,
        )
    }

    private fun secondOrderPass(f0: Double, q: Double, fs: Double, highPass: Boolean): Biquad {
        val w0 = 2 * PI * f0 / fs
        val alpha = sin(w0) / (2 * q)
        val c = cos(w0)
        return if (highPass) {
            normalize((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + alpha, -2 * c, 1 - alpha)
        } else {
            normalize((1 - c) / 2, 1 - c, (1 - c) / 2, 1 + alpha, -2 * c, 1 - alpha)
        }
    }

    /** 一阶高通/低通（双线性变换），用 biquad 形式表示（b2 = a2 = 0）。 */
    private fun firstOrderPass(f0: Double, fs: Double, highPass: Boolean): Biquad {
        val k = tan(PI * f0 / fs)
        val a0 = k + 1
        val a1 = (k - 1) / a0
        return if (highPass) Biquad(1 / a0, -1 / a0, 0.0, a1, 0.0)
        else Biquad(k / a0, k / a0, 0.0, a1, 0.0)
    }

    /** Butterworth 各节的 Q 值。 */
    private fun butterworthQs(order: Int): List<Double> {
        val pairs = order / 2
        return (1..pairs).map { k ->
            // 偶数阶极点角 (2k-1)π/2n；奇数阶（另有一节一阶）极点角 kπ/n
            val theta = if (order % 2 == 0) PI * (2 * k - 1) / (2.0 * order) else PI * k / order
            1.0 / (2.0 * cos(theta))
        }
    }

    private fun cut(f0: Double, q: Double, slope: Int, fs: Double, highPass: Boolean): List<Biquad> {
        val order = (slope / 6).coerceIn(1, 8)
        if (order == 1) return listOf(firstOrderPass(f0, fs, highPass))
        if (order == 2) return listOf(secondOrderPass(f0, q, fs, highPass)) // 12 dB/oct 时 Q 可调（0.707 为 Butterworth）
        val sections = ArrayList<Biquad>()
        if (order % 2 == 1) sections += firstOrderPass(f0, fs, highPass)
        butterworthQs(order).forEach { sections += secondOrderPass(f0, it, fs, highPass) }
        return sections
    }

    private fun notch(f0: Double, q: Double, fs: Double): Biquad {
        val w0 = 2 * PI * f0 / fs
        val alpha = sin(w0) / (2 * q)
        val c = cos(w0)
        return normalize(1.0, -2 * c, 1.0, 1 + alpha, -2 * c, 1 - alpha)
    }

    private fun bandPass(f0: Double, q: Double, fs: Double): Biquad {
        val w0 = 2 * PI * f0 / fs
        val alpha = sin(w0) / (2 * q)
        val c = cos(w0)
        // 峰值增益 0 dB 的带通
        return normalize(alpha, 0.0, -alpha, 1 + alpha, -2 * c, 1 - alpha)
    }

    private fun allPass(f0: Double, q: Double, fs: Double): Biquad {
        val w0 = 2 * PI * f0 / fs
        val alpha = sin(w0) / (2 * q)
        val c = cos(w0)
        return normalize(1 - alpha, -2 * c, 1 + alpha, 1 + alpha, -2 * c, 1 - alpha)
    }
}
