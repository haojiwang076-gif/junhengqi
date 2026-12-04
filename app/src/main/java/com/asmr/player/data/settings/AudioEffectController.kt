package com.asmr.player.data.settings

import android.content.Context
import android.media.audiofx.Equalizer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class EqualizerSettings(
    val enabled: Boolean = false,
    val bandLevels: List<Int> = List(10) { 0 },
    /** 参数均衡频段；为空时由旧的 10 段 [bandLevels] 换算。 */
    val parametricBands: List<ParametricEqBand> = emptyList(),
    /** 均衡器前级增益（dB） */
    val eqPreampDb: Float = 0f,
    /** 动态去齿音强度 0..1，0 = 关 */
    val deEsserAmount: Float = 0f,
    /** 耳机交叉馈送：0 关，1 轻，2 中，3 强 */
    val crossfeedLevel: Int = 0,
    val virtualizerStrength: Int = 0,
    val channelEnabled: Boolean = false,
    val channelExpanded: Boolean = true,
    val balance: Float = 0f,
    val presetName: String = "默认",
    val originalGain: Float = 1f,
    val reverbEnabled: Boolean = false,
    val reverbPreset: String = "无",
    val reverbWet: Int = 0,
    val volumeThresholdExpanded: Boolean = true,
    val stereoEnabled: Boolean = false,
    val stereoExpanded: Boolean = true,
    val orbitEnabled: Boolean = false,
    val orbitSpeed: Float = 25f,
    val orbitDistance: Float = 5f,
    val orbitAzimuthDeg: Float = 0f,
    val channelMode: Int = 0,
    val volumeThresholdEnabled: Boolean = false,
    val volumeThresholdMode: Int = 1,
    val volumeThresholdMinDb: Float = -24f,
    val volumeThresholdMaxDb: Float = -6f,
    val volumeLoudnessTargetDb: Float = -18f,
    val sceneEffectEnabled: Boolean = false,
    val sceneEffectPresetId: String = SceneEffectPresets.DefaultPresetId,
    val sceneEffectAmount: Int = SceneEffectPresets.DefaultAmount,
    val sceneEffectExpanded: Boolean = true,
    val speedPitchEnabled: Boolean = true,
    val speedPitchExpanded: Boolean = true,
    val equalizerExpanded: Boolean = true,
    val eqPresetStrengthPercent: Int = 100
)

/** 实际生效的参数均衡频段。 */
fun EqualizerSettings.effectiveParametricBands(): List<ParametricEqBand> =
    parametricBands.ifEmpty { ParametricEq.fromLegacyLevels(bandLevels) }

@Singleton
class AudioEffectController @Inject constructor(
    @ApplicationContext private val context: Context
) {
    val equalizerSettings: Flow<EqualizerSettings> = context.settingsDataStore.data.map { prefs ->
        val enabled = prefs[SettingsKeys.EQ_ENABLED] ?: false
        val levels = (0 until 10).map { idx -> prefs[SettingsKeys.eqBandLevel(idx)] ?: 0 }
        val virt = prefs[SettingsKeys.EQ_VIRTUALIZER_STRENGTH] ?: 0
        val parametricBands = ParametricEq.decode(prefs[SettingsKeys.EQ_PARAMETRIC_BANDS])
        val eqPreampDb = prefs[SettingsKeys.EQ_PREAMP_DB] ?: 0f
        val deEsserAmount = prefs[SettingsKeys.FX_DE_ESSER_AMOUNT] ?: 0f
        val crossfeedLevel = prefs[SettingsKeys.FX_CROSSFEED_LEVEL] ?: 0
        val bal = prefs[SettingsKeys.EQ_BALANCE] ?: 0f
        val preset = prefs[SettingsKeys.EQ_PRESET_NAME] ?: "自定义"
        val gain = prefs[SettingsKeys.FX_ORIGINAL_GAIN] ?: 1f
        val reverbEnabled = prefs[SettingsKeys.FX_REVERB_ENABLED] ?: false
        val reverbPreset = prefs[SettingsKeys.FX_REVERB_PRESET] ?: "无"
        val reverbWet = prefs[SettingsKeys.FX_REVERB_WET] ?: 0
        val orbitEnabled = prefs[SettingsKeys.FX_ORBIT_ENABLED] ?: false
        val orbitSpeed = prefs[SettingsKeys.FX_ORBIT_SPEED] ?: 25f
        val orbitDistance = prefs[SettingsKeys.FX_ORBIT_DISTANCE] ?: 5f
        val channelMode = prefs[SettingsKeys.FX_CHANNEL_MODE] ?: 0
        val channelEnabled = prefs[SettingsKeys.FX_CHANNEL_ENABLED] ?: (bal != 0f || channelMode != 0)
        val channelExpanded = prefs[SettingsKeys.UI_FX_CHANNEL_EXPANDED] ?: true
        val vtEnabled = prefs[SettingsKeys.FX_VOLUME_THRESHOLD_ENABLED] ?: false
        val vtMode = prefs[SettingsKeys.FX_VOLUME_THRESHOLD_MODE] ?: 1
        val vtMinDb = prefs[SettingsKeys.FX_VOLUME_THRESHOLD_MIN_DB] ?: -24f
        val vtMaxDb = prefs[SettingsKeys.FX_VOLUME_THRESHOLD_MAX_DB] ?: -6f
        val loudnessTargetDb = prefs[SettingsKeys.FX_VOLUME_LOUDNESS_TARGET_DB] ?: -18f
        val volumeThresholdExpanded = prefs[SettingsKeys.UI_FX_VOLUME_THRESHOLD_EXPANDED] ?: true
        val sceneEffectEnabled = prefs[SettingsKeys.FX_SCENE_ENABLED] ?: false
        val sceneEffectPresetId = prefs[SettingsKeys.FX_SCENE_PRESET_ID] ?: SceneEffectPresets.DefaultPresetId
        val sceneEffectAmount = (prefs[SettingsKeys.FX_SCENE_AMOUNT] ?: SceneEffectPresets.DefaultAmount).coerceIn(0, 100)
        val sceneEffectExpanded = prefs[SettingsKeys.UI_FX_SCENE_EXPANDED] ?: true
        val stereoEnabled = prefs[SettingsKeys.FX_STEREO_ENABLED] ?: false
        val stereoExpanded = prefs[SettingsKeys.UI_FX_STEREO_EXPANDED] ?: true
        val orbitAzimuthDeg = prefs[SettingsKeys.FX_ORBIT_AZIMUTH_DEG] ?: 0f
        val speedPitchEnabled = prefs[SettingsKeys.UI_FX_SPEED_PITCH_ENABLED] ?: true
        val speedPitchExpanded = prefs[SettingsKeys.UI_FX_SPEED_PITCH_EXPANDED] ?: true
        val equalizerExpanded = prefs[SettingsKeys.UI_FX_EQUALIZER_EXPANDED] ?: true
        EqualizerSettings(
            enabled = enabled,
            bandLevels = levels,
            parametricBands = parametricBands,
            eqPreampDb = eqPreampDb,
            eqPresetStrengthPercent = (prefs[SettingsKeys.EQ_PRESET_STRENGTH] ?: 100).coerceIn(0, 150),
            deEsserAmount = deEsserAmount,
            crossfeedLevel = crossfeedLevel,
            virtualizerStrength = virt,
            channelEnabled = channelEnabled,
            channelExpanded = channelExpanded,
            balance = bal,
            presetName = preset,
            originalGain = gain,
            reverbEnabled = reverbEnabled,
            reverbPreset = reverbPreset,
            reverbWet = reverbWet,
            volumeThresholdExpanded = volumeThresholdExpanded,
            stereoEnabled = stereoEnabled,
            stereoExpanded = stereoExpanded,
            orbitEnabled = orbitEnabled,
            orbitSpeed = orbitSpeed,
            orbitDistance = orbitDistance,
            orbitAzimuthDeg = orbitAzimuthDeg,
            channelMode = channelMode,
            volumeThresholdEnabled = vtEnabled,
            volumeThresholdMode = vtMode,
            volumeThresholdMinDb = vtMinDb,
            volumeThresholdMaxDb = vtMaxDb,
            volumeLoudnessTargetDb = loudnessTargetDb,
            sceneEffectEnabled = sceneEffectEnabled,
            sceneEffectPresetId = sceneEffectPresetId,
            sceneEffectAmount = sceneEffectAmount,
            sceneEffectExpanded = sceneEffectExpanded,
            speedPitchEnabled = speedPitchEnabled,
            speedPitchExpanded = speedPitchExpanded,
            equalizerExpanded = equalizerExpanded
        )
    }

    fun applyTo(equalizer: Equalizer, settings: EqualizerSettings) {
        // Always enable the equalizer object itself, but apply flat response when disabled
        if (!equalizer.enabled) {
            equalizer.enabled = true
        }
        
        val bands = equalizer.numberOfBands.toInt()
        val minLevel = equalizer.bandLevelRange[0].toInt()
        val maxLevel = equalizer.bandLevelRange[1].toInt()
        val levels = if (settings.enabled) settings.bandLevels else List(10) { 0 }
        
        if (levels.isEmpty() || bands <= 0) return
        
        val targetHz = intArrayOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
        val centerHz = IntArray(bands) { idx ->
            (equalizer.getCenterFreq(idx.toShort()).toLong() / 1000L).toInt().coerceAtLeast(1)
        }
        val sum = IntArray(bands)
        val count = IntArray(bands)
        val takeN = minOf(levels.size, targetHz.size)
        
        for (i in 0 until takeN) {
            val hz = targetHz[i]
            var best = 0
            var bestDist = Int.MAX_VALUE
            for (b in 0 until bands) {
                val d = kotlin.math.abs(centerHz[b] - hz)
                if (d < bestDist) {
                    bestDist = d
                    best = b
                }
            }
            sum[best] += levels[i]
            count[best] += 1
        }
        
        for (b in 0 until bands) {
            val raw = if (count[b] == 0) 0 else (sum[b] / count[b])
            val clamped = raw.coerceIn(minLevel, maxLevel).toShort()
            try {
                equalizer.setBandLevel(b.toShort(), clamped)
            } catch (e: Exception) {
                // Ignore errors for individual bands
            }
        }
    }
}
