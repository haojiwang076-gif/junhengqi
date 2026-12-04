package com.asmr.player.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.asmr.player.data.settings.Biquad
import com.asmr.player.data.settings.ParametricChannel
import com.asmr.player.data.settings.ParametricEq
import com.asmr.player.data.settings.ParametricEqBand
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 参数均衡处理器（类名沿用旧的图示均衡，方便注入处不用改）。
 *
 * 每个频段可设类型（峰值/低架/高架/低切/高切/陷波/带通/全通）、频率、增益、Q、斜率和作用声道，
 * 外加前级增益。滤波器按 RBJ Audio EQ Cookbook 设计，用 Transposed Direct Form II 双精度计算。
 */
@UnstableApi
class GraphicEqualizerAudioProcessor : BaseAudioProcessor(), RuntimeAudioProcessor {

    private class Section(val coefficients: Biquad, val channelMask: Int)

    private val lock = Any()

    private var passthrough = false
    private var activeSections: Array<Section> = emptyArray()
    private var activePreampGain = 1.0
    private var state1: Array<DoubleArray> = emptyArray()
    private var state2: Array<DoubleArray> = emptyArray()
    private var activeChannelCount = 0
    private var activeSampleRate = 0

    private var pendingEnabled = false
    private var pendingBands: List<ParametricEqBand> = emptyList()
    private var pendingPreampDb = 0f
    private var pendingStrength = 1f
    private var headroomBands: List<ParametricEqBand> = emptyList()
    private var headroomSampleRate = 0
    private var headroomStrength = 1f
    private var headroomPreampDb = 0f
    private var compensatedPreampDb = 0f
    private var settingsDirty = true

    @Volatile
    private var runtimeActive = false

    // ---- 动态去齿音 ----
    private var pendingDeEsserAmount = 0f
    private var activeDeEsserAmount = 0f
    private var deEsserHp: Biquad? = null
    private var deHpS1 = DoubleArray(0)
    private var deHpS2 = DoubleArray(0)
    private var deHighEnv = DoubleArray(0)
    private var deFullEnv = DoubleArray(0)
    private var deGain = DoubleArray(0)
    private var deAttack = 0.0
    private var deRelease = 0.0
    private var deGainSmooth = 0.0

    // ---- 耳机交叉馈送 ----
    private var pendingCrossfeedLevel = 0
    private var activeCrossfeedAmount = 0.0
    private var cfLpCoef = 0.0
    private var cfLpL = 0.0
    private var cfLpR = 0.0
    private var cfDelayL = DoubleArray(1)
    private var cfDelayR = DoubleArray(1)
    private var cfDelayIndex = 0

    private var frame = DoubleArray(2)

    // ---- 定时关闭前的渐弱 ----
    @Volatile
    private var sleepFadeTarget = 1.0
    private var sleepFadeCurrent = 1.0

    /** 定时关闭渐弱用的输出增益 0..1；1 = 不处理。独立于播放器音量，不会被切歌淡入覆盖。 */
    fun setSleepFadeGain(gain: Float) {
        sleepFadeTarget = gain.coerceIn(0f, 1f).toDouble()
        synchronized(lock) { updateRuntimeActiveLocked() }
    }

    /** 动态去齿音强度 0..1（0 = 关）。只在“嘶”“次”这类齿音冲出来时压低 5kHz 以上，平时不动。 */
    fun setDeEsser(amount: Float) {
        val value = amount.coerceIn(0f, 1f)
        synchronized(lock) {
            if (pendingDeEsserAmount != value) {
                pendingDeEsserAmount = value
                settingsDirty = true
                updateRuntimeActiveLocked()
            }
        }
    }

    /** 耳机交叉馈送：0 关，1 轻，2 中，3 强。把一侧的低频稍微延迟后混进另一侧，模拟音箱听感，减轻耳朵疲劳。 */
    fun setCrossfeed(level: Int) {
        val value = level.coerceIn(0, 3)
        synchronized(lock) {
            if (pendingCrossfeedLevel != value) {
                pendingCrossfeedLevel = value
                settingsDirty = true
                updateRuntimeActiveLocked()
            }
        }
    }

    fun setEnabled(enabled: Boolean) {
        synchronized(lock) {
            if (pendingEnabled != enabled) {
                pendingEnabled = enabled
                settingsDirty = true
                updateRuntimeActiveLocked()
            }
        }
    }

    /** 兼容旧接口：10 段图示均衡增益（0.01 dB）。 */
    fun setBandLevels(levels: List<Int>) {
        setParametric(ParametricEq.fromLegacyLevels(levels), pendingPreampDb)
    }

    fun setParametric(bands: List<ParametricEqBand>, preampDb: Float, strengthPercent: Int = 100) {
        val normalized = bands.take(ParametricEq.MAX_BANDS).map { it.sanitized() }
        val preamp = preampDb.coerceIn(ParametricEq.MIN_PREAMP_DB, ParametricEq.MAX_PREAMP_DB)
        val strength = strengthPercent.coerceIn(0, 150) / 100f
        synchronized(lock) {
            if (pendingBands != normalized || pendingPreampDb != preamp || pendingStrength != strength) {
                pendingBands = normalized
                pendingPreampDb = preamp
                pendingStrength = strength
                settingsDirty = true
                updateRuntimeActiveLocked()
            }
        }
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        passthrough =
            inputAudioFormat.channelCount <= 0 ||
                (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
                    inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT)
        synchronized(lock) {
            settingsDirty = true
            updateRuntimeActiveLocked()
        }
        return inputAudioFormat
    }

    override fun isRuntimeActive(): Boolean = runtimeActive

    override fun onFlush() {
        clearFilterState()
    }

    override fun onReset() {
        passthrough = false
        activeSections = emptyArray()
        state1 = emptyArray()
        state2 = emptyArray()
        activeChannelCount = 0
        activeSampleRate = 0
        synchronized(lock) {
            settingsDirty = true
            updateRuntimeActiveLocked()
        }
    }

    private fun updateRuntimeActiveLocked() {
        val eqActive = pendingEnabled && pendingStrength > 0f && (
            abs(pendingPreampDb) > 0.01f || pendingBands.any { band ->
                band.enabled && (!band.filterType.usesGain || abs(band.gainDb) > 0.01f)
            }
        )
        runtimeActive = !passthrough && (
            eqActive || pendingDeEsserAmount > 0f || pendingCrossfeedLevel > 0 ||
                sleepFadeTarget < 0.999 || sleepFadeCurrent < 0.999
            )
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return

        rebuildFiltersIfNeeded()

        val count = inputBuffer.remaining()
        val outputBuffer = replaceOutputBuffer(count)
        outputBuffer.order(ByteOrder.LITTLE_ENDIAN)

        if (passthrough || (activeSections.isEmpty() && activePreampGain == 1.0 &&
                activeDeEsserAmount <= 0f && activeCrossfeedAmount <= 0.0 &&
                sleepFadeTarget >= 0.999 && sleepFadeCurrent >= 0.999)
        ) {
            sleepFadeCurrent = sleepFadeTarget
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        val encoding = inputAudioFormat.encoding
        val channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        if (frame.size < channelCount) frame = DoubleArray(channelCount)
        val bytesPerSample = if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2

        while (inputBuffer.remaining() >= channelCount * bytesPerSample) {
            for (channel in 0 until channelCount) {
                frame[channel] = if (bytesPerSample == 4) inputBuffer.float.toDouble() else inputBuffer.short / 32768.0
            }
            processFrame(frame, channelCount)
            for (channel in 0 until channelCount) {
                val sample = frame[channel].coerceIn(-1.0, 1.0)
                if (bytesPerSample == 4) {
                    outputBuffer.putFloat(sample.toFloat())
                } else {
                    outputBuffer.putShort(
                        (sample * 32767.0).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                            .toShort()
                    )
                }
            }
        }

        if (inputBuffer.hasRemaining()) {
            outputBuffer.put(inputBuffer)
        }
        outputBuffer.flip()
        // 渐弱结束、音量恢复后，如果没有别的效果在用，就让处理器重新变回直通
        if (sleepFadeTarget >= 0.999 && sleepFadeCurrent >= 0.999) {
            synchronized(lock) { updateRuntimeActiveLocked() }
        }
    }

    private fun rebuildFiltersIfNeeded() {
        val sampleRate = inputAudioFormat.sampleRate
        val channelCount = inputAudioFormat.channelCount

        val enabled: Boolean
        val bands: List<ParametricEqBand>
        val preampDb: Float
        val strength: Float
        val deEsserAmount: Float
        val crossfeedLevel: Int
        synchronized(lock) {
            if (!settingsDirty && sampleRate == activeSampleRate && channelCount == activeChannelCount) {
                return
            }
            enabled = pendingEnabled
            bands = pendingBands
            preampDb = pendingPreampDb
            strength = pendingStrength
            deEsserAmount = pendingDeEsserAmount
            crossfeedLevel = pendingCrossfeedLevel
            settingsDirty = false
        }

        val formatChanged = sampleRate != activeSampleRate || channelCount != activeChannelCount
        activeSampleRate = sampleRate
        activeChannelCount = channelCount
        configureDeEsser(deEsserAmount, sampleRate, channelCount, formatChanged)
        configureCrossfeed(crossfeedLevel, sampleRate, channelCount, formatChanged)

        if (passthrough || !enabled || strength == 0f || sampleRate <= 0 || channelCount <= 0) {
            activeSections = emptyArray()
            activePreampGain = 1.0
            state1 = emptyArray()
            state2 = emptyArray()
            return
        }

        val sections = ArrayList<Section>()
        for (band in bands) {
            if (!band.enabled) continue
            val mask = when (band.channelTarget) {
                ParametricChannel.Both -> ALL_CHANNELS
                ParametricChannel.Left -> 1
                ParametricChannel.Right -> if (channelCount >= 2) 2 else 0
            }
            if (mask == 0) continue
            ParametricEq.designAtStrength(band, sampleRate, strength).forEach { sections += Section(it, mask) }
        }

        val previousCount = activeSections.size
        activeSections = sections.toTypedArray()
        if (headroomBands != bands || headroomSampleRate != sampleRate ||
            headroomStrength != strength || headroomPreampDb != preampDb
        ) {
            compensatedPreampDb = ParametricEq.preampAtStrength(bands, preampDb, strength, sampleRate)
            headroomBands = bands
            headroomSampleRate = sampleRate
            headroomStrength = strength
            headroomPreampDb = preampDb
        }
        activePreampGain = 10.0.pow(compensatedPreampDb / 20.0)
        // 结构没变时保留滤波器状态，拖动参数时不会有爆音
        if (formatChanged || previousCount != activeSections.size || state1.firstOrNull()?.size != channelCount) {
            state1 = Array(activeSections.size) { DoubleArray(channelCount) }
            state2 = Array(activeSections.size) { DoubleArray(channelCount) }
        }
    }

    private fun configureDeEsser(amount: Float, sampleRate: Int, channelCount: Int, formatChanged: Boolean) {
        activeDeEsserAmount = if (passthrough || sampleRate <= 0) 0f else amount
        if (activeDeEsserAmount <= 0f) return
        // 齿音集中在 5–10kHz：用 4.5kHz 高通取出“嘶”声部分，单独检测和压低
        val cutoff = (4500.0).coerceAtMost(sampleRate * 0.45)
        deEsserHp = highPass(cutoff, 0.707, sampleRate)
        if (formatChanged || deHpS1.size != channelCount) {
            deHpS1 = DoubleArray(channelCount)
            deHpS2 = DoubleArray(channelCount)
            deHighEnv = DoubleArray(channelCount)
            deFullEnv = DoubleArray(channelCount)
            deGain = DoubleArray(channelCount) { 1.0 }
        }
        deAttack = 1.0 - exp(-1.0 / (0.0008 * sampleRate))
        deRelease = 1.0 - exp(-1.0 / (0.060 * sampleRate))
        deGainSmooth = 1.0 - exp(-1.0 / (0.002 * sampleRate))
    }

    private fun configureCrossfeed(level: Int, sampleRate: Int, channelCount: Int, formatChanged: Boolean) {
        activeCrossfeedAmount = if (passthrough || sampleRate <= 0 || channelCount < 2) 0.0 else when (level) {
            1 -> 10.0.pow(-13.5 / 20.0)
            2 -> 10.0.pow(-9.5 / 20.0)
            3 -> 10.0.pow(-6.0 / 20.0)
            else -> 0.0
        }
        if (activeCrossfeedAmount <= 0.0) return
        // 对侧只混入 700Hz 以下的低频，并延迟约 0.3ms（声音绕过头部到另一只耳朵的时间）
        cfLpCoef = 1.0 - exp(-2.0 * PI * 700.0 / sampleRate)
        val delaySamples = (0.0003 * sampleRate).roundToInt().coerceIn(1, 64)
        if (formatChanged || cfDelayL.size != delaySamples) {
            cfDelayL = DoubleArray(delaySamples)
            cfDelayR = DoubleArray(delaySamples)
            cfDelayIndex = 0
            cfLpL = 0.0
            cfLpR = 0.0
        }
    }

    private fun processFrame(frame: DoubleArray, channelCount: Int) {
        if (activeSections.isNotEmpty() || activePreampGain != 1.0) {
            for (channel in 0 until channelCount) frame[channel] = processSample(frame[channel], channel)
        }
        if (activeDeEsserAmount > 0f) {
            val hp = deEsserHp
            if (hp != null) {
                val amount = activeDeEsserAmount.toDouble()
                // 强度越大，判定为齿音的门槛越低、最多压得越狠
                val ratioThreshold = 0.55 - 0.30 * amount
                val maxCutDb = 4.0 + 8.0 * amount
                for (channel in 0 until channelCount.coerceAtMost(deHpS1.size)) {
                    val x = frame[channel]
                    val high = hp.b0 * x + deHpS1[channel]
                    deHpS1[channel] = hp.b1 * x - hp.a1 * high + deHpS2[channel]
                    deHpS2[channel] = hp.b2 * x - hp.a2 * high
                    val highAbs = abs(high)
                    val fullAbs = abs(x)
                    deHighEnv[channel] += (if (highAbs > deHighEnv[channel]) deAttack else deRelease) * (highAbs - deHighEnv[channel])
                    deFullEnv[channel] += (if (fullAbs > deFullEnv[channel]) deAttack else deRelease) * (fullAbs - deFullEnv[channel])
                    val threshold = maxOf(deFullEnv[channel] * ratioThreshold, 0.003)
                    val target = if (deHighEnv[channel] > threshold) {
                        val overDb = 20.0 * log10(deHighEnv[channel] / threshold)
                        10.0.pow(-minOf(overDb * 0.8, maxCutDb) / 20.0)
                    } else 1.0
                    deGain[channel] += deGainSmooth * (target - deGain[channel])
                    frame[channel] = x - (1.0 - deGain[channel]) * high
                }
            }
        }
        if (activeCrossfeedAmount > 0.0 && channelCount >= 2) {
            val left = frame[0]
            val right = frame[1]
            cfLpL += cfLpCoef * (left - cfLpL)
            cfLpR += cfLpCoef * (right - cfLpR)
            val delayedL = cfDelayL[cfDelayIndex]
            val delayedR = cfDelayR[cfDelayIndex]
            cfDelayL[cfDelayIndex] = cfLpL
            cfDelayR[cfDelayIndex] = cfLpR
            cfDelayIndex = (cfDelayIndex + 1) % cfDelayL.size
            val a = activeCrossfeedAmount
            val norm = 1.0 / (1.0 + a)
            frame[0] = (left + a * delayedR) * norm
            frame[1] = (right + a * delayedL) * norm
        }
        val fadeTarget = sleepFadeTarget
        if (fadeTarget < 0.999 || sleepFadeCurrent < 0.999) {
            // 每个采样平滑靠近目标（约 50ms），避免台阶声
            sleepFadeCurrent += (fadeTarget - sleepFadeCurrent) * SLEEP_FADE_SMOOTH
            if (fadeTarget >= 0.999 && sleepFadeCurrent > 0.9995) sleepFadeCurrent = 1.0
            for (channel in 0 until channelCount) frame[channel] *= sleepFadeCurrent
        }
    }

    private fun processSample(sample: Double, channel: Int): Double {
        var output = sample * activePreampGain
        val bit = if (channel < 30) 1 shl channel else 0
        for (index in activeSections.indices) {
            val section = activeSections[index]
            if (section.channelMask and bit == 0) continue
            val c = section.coefficients
            val s1 = state1[index]
            val s2 = state2[index]
            val next = c.b0 * output + s1[channel]
            s1[channel] = c.b1 * output - c.a1 * next + s2[channel]
            s2[channel] = c.b2 * output - c.a2 * next
            output = next
        }
        return output
    }

    private fun highPass(frequency: Double, q: Double, sampleRate: Int): Biquad {
        val w0 = 2.0 * PI * frequency / sampleRate
        val alpha = sin(w0) / (2.0 * q)
        val cosW = cos(w0)
        val a0 = 1.0 + alpha
        return Biquad(
            b0 = (1.0 + cosW) / 2.0 / a0,
            b1 = -(1.0 + cosW) / a0,
            b2 = (1.0 + cosW) / 2.0 / a0,
            a1 = -2.0 * cosW / a0,
            a2 = (1.0 - alpha) / a0
        )
    }

    private fun clearFilterState() {
        deHpS1.fill(0.0)
        deHpS2.fill(0.0)
        deHighEnv.fill(0.0)
        deFullEnv.fill(0.0)
        deGain.fill(1.0)
        cfDelayL.fill(0.0)
        cfDelayR.fill(0.0)
        cfLpL = 0.0
        cfLpR = 0.0
        for (index in state1.indices) {
            state1[index].fill(0.0)
            state2[index].fill(0.0)
        }
    }

    private companion object {
        const val ALL_CHANNELS = 0x7FFFFFFF
        const val SLEEP_FADE_SMOOTH = 0.0005
    }
}
