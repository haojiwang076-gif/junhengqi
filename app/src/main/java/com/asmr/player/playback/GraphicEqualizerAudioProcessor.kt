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
import kotlin.math.abs
import kotlin.math.pow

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
    private var settingsDirty = true

    @Volatile
    private var runtimeActive = false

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

    fun setParametric(bands: List<ParametricEqBand>, preampDb: Float) {
        val normalized = bands.take(ParametricEq.MAX_BANDS).map { it.sanitized() }
        val preamp = preampDb.coerceIn(ParametricEq.MIN_PREAMP_DB, ParametricEq.MAX_PREAMP_DB)
        synchronized(lock) {
            if (pendingBands != normalized || pendingPreampDb != preamp) {
                pendingBands = normalized
                pendingPreampDb = preamp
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
        runtimeActive = !passthrough && pendingEnabled && (
            abs(pendingPreampDb) > 0.01f || pendingBands.any { band ->
                band.enabled && (!band.filterType.usesGain || abs(band.gainDb) > 0.01f)
            }
        )
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return

        rebuildFiltersIfNeeded()

        val count = inputBuffer.remaining()
        val outputBuffer = replaceOutputBuffer(count)
        outputBuffer.order(ByteOrder.LITTLE_ENDIAN)

        if (passthrough || (activeSections.isEmpty() && activePreampGain == 1.0)) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        val encoding = inputAudioFormat.encoding
        val channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)

        if (encoding == C.ENCODING_PCM_FLOAT) {
            while (inputBuffer.remaining() >= channelCount * 4) {
                for (channel in 0 until channelCount) {
                    val sample = processSample(inputBuffer.float.toDouble(), channel)
                    outputBuffer.putFloat(sample.coerceIn(-1.0, 1.0).toFloat())
                }
            }
        } else {
            while (inputBuffer.remaining() >= channelCount * 2) {
                for (channel in 0 until channelCount) {
                    val input = inputBuffer.short / 32768.0
                    val sample = processSample(input, channel).coerceIn(-1.0, 1.0)
                    val output = (sample * 32767.0)
                        .toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort()
                    outputBuffer.putShort(output)
                }
            }
        }

        if (inputBuffer.hasRemaining()) {
            outputBuffer.put(inputBuffer)
        }
        outputBuffer.flip()
    }

    private fun rebuildFiltersIfNeeded() {
        val sampleRate = inputAudioFormat.sampleRate
        val channelCount = inputAudioFormat.channelCount

        val enabled: Boolean
        val bands: List<ParametricEqBand>
        val preampDb: Float
        synchronized(lock) {
            if (!settingsDirty && sampleRate == activeSampleRate && channelCount == activeChannelCount) {
                return
            }
            enabled = pendingEnabled
            bands = pendingBands
            preampDb = pendingPreampDb
            settingsDirty = false
        }

        val formatChanged = sampleRate != activeSampleRate || channelCount != activeChannelCount
        activeSampleRate = sampleRate
        activeChannelCount = channelCount

        if (passthrough || !enabled || sampleRate <= 0 || channelCount <= 0) {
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
            ParametricEq.design(band, sampleRate).forEach { sections += Section(it, mask) }
        }

        val previousCount = activeSections.size
        activeSections = sections.toTypedArray()
        activePreampGain = 10.0.pow(preampDb / 20.0)
        // 结构没变时保留滤波器状态，拖动参数时不会有爆音
        if (formatChanged || previousCount != activeSections.size || state1.firstOrNull()?.size != channelCount) {
            state1 = Array(activeSections.size) { DoubleArray(channelCount) }
            state2 = Array(activeSections.size) { DoubleArray(channelCount) }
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

    private fun clearFilterState() {
        for (index in state1.indices) {
            state1[index].fill(0.0)
            state2[index].fill(0.0)
        }
    }

    private companion object {
        const val ALL_CHANNELS = 0x7FFFFFFF
    }
}
