package com.asmr.player.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import com.asmr.player.data.settings.AsmrPreset
import com.asmr.player.data.settings.EqualizerPresets
import com.asmr.player.data.settings.ParametricEq
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin

class EqualizerPresetResponseTest {
    @Test
    fun tunedCurvesHaveContrastAndHeadroomAtCommonSampleRates() {
        for (rate in listOf(44_100, 48_000, 96_000)) {
            for (preset in EqualizerPresets.DefaultPresets.drop(1)) {
                val bands = preset.parametricBands()
                val response = (0..240).map { step ->
                    val frequency = 30 * (20_000.0 / 30).pow(step / 240.0)
                    ParametricEq.responseDb(bands, preset.preampDb ?: 0f, frequency, rate)
                }
                val peak = response.max()
                assertTrue("${preset.name} at ${rate}Hz peak $peak", peak < 0.1)
                assertTrue(preset.name, peak - response.min() >= 7)
            }
        }
    }

    @Test
    fun switchingPresetsOnRunningProcessorChangesBassAndTrebleBalance() {
        val processor = GraphicEqualizerAudioProcessor()
        processor.configure(AudioFormat(48_000, 1, C.ENCODING_PCM_FLOAT))
        processor.flush()
        processor.setEnabled(true)

        fun balance(preset: AsmrPreset): Double {
            processor.setParametric(preset.parametricBands(), preset.preampDb ?: 0f)
            return toneLevel(processor, 100) - toneLevel(processor, 6000)
        }

        val presets = EqualizerPresets.DefaultPresets
        val flat = balance(presets.first())
        val bass = balance(presets.single { "(Bass Boost)" in it.name })
        val crisp = balance(presets.single { "(Tapping-Crisp)" in it.name })
        assertTrue("Bass boost relative to default: ${bass - flat}", bass - flat > 7)
        assertTrue("Crisp tapping relative to default: ${crisp - flat}", crisp - flat < -10)
    }

    @Test
    fun strengthChangesTheFrequencyBalanceAndZeroBypassesEq() {
        val processor = GraphicEqualizerAudioProcessor()
        processor.configure(AudioFormat(48_000, 1, C.ENCODING_PCM_FLOAT))
        processor.flush()
        processor.setEnabled(true)
        val preset = EqualizerPresets.DefaultPresets.single { "(Bass Boost)" in it.name }
        fun balance(strength: Int): Double {
            processor.setParametric(preset.parametricBands(), preset.preampDb ?: 0f, strength)
            return toneLevel(processor, 100) - toneLevel(processor, 6000)
        }

        assertTrue(kotlin.math.abs(balance(0)) < 0.1)
        val original = balance(100)
        assertTrue(balance(50) < original - 3)
        assertTrue(balance(150) > original + 3)
        assertTrue(toneLevel(processor, 60) < -16.9)
    }

    @Test
    fun cutFilterFadesInBelowFullStrength() {
        val preset = EqualizerPresets.DefaultPresets.single { "(De-rumble)" in it.name }
        val band = preset.parametricBands().single()
        fun response(strength: Float) = ParametricEq.designAtStrength(band, 48_000, strength)
            .sumOf { it.magnitudeDb(30.0, 48_000.0) }

        assertTrue(response(0.1f) > response(0.5f))
        assertTrue(response(0.5f) > response(1f))
    }

    private fun toneLevel(processor: GraphicEqualizerAudioProcessor, hz: Int): Double {
        val samples = 9600
        val buffer = ByteBuffer.allocateDirect(samples * 4).order(ByteOrder.nativeOrder())
        repeat(samples) { i -> buffer.putFloat((0.2 * sin(2 * PI * hz * i / 48_000)).toFloat()) }
        buffer.flip()
        processor.queueInput(buffer)
        val output = processor.output.order(ByteOrder.nativeOrder()).asFloatBuffer()
        val energy = (samples / 2 until samples).sumOf { output[it].toDouble().pow(2) }
        return 10 * log10(energy / (samples / 2))
    }
}
