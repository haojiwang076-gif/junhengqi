package com.asmr.player.data.settings

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class AsmrPreset(
    val name: String,
    val bandLevels: List<Int>,
    val virtualizerStrength: Int = 0,
    val isCustom: Boolean = false,
    /** 参数均衡频段；为 null 时按 [bandLevels] 换算（旧版预设）。 */
    val bands: List<ParametricEqBand>? = null,
    /** 前级增益（dB）；为 null 时为 0。 */
    val preampDb: Float? = null
) {
    fun parametricBands(): List<ParametricEqBand> =
        bands?.takeIf { it.isNotEmpty() }?.map { it.sanitized() } ?: ParametricEq.fromLegacyLevels(bandLevels)
}

object EqualizerPresets {
    private val gson = Gson()
    
    val DefaultPresets = listOf(
        AsmrPreset(
            name = "默认",
            bandLevels = listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            virtualizerStrength = 0
        ),
        AsmrPreset(
            name = "清亮 (Bright)",
            bandLevels = listOf(-603, -583, -391, -401, -227, -32, 116, 497, 884, 990),
            virtualizerStrength = 200,
            bands = listOf(
                ParametricEqBand(type = "LowShelf", frequencyHz = 120f, gainDb = -6f, q = 0.7f, slopeDbPerOct = 12),
                ParametricEqBand(type = "Peak", frequencyHz = 300f, gainDb = -4f, q = 0.8f, slopeDbPerOct = 12),
                ParametricEqBand(type = "HighShelf", frequencyHz = 4000f, gainDb = 10f, q = 0.6f, slopeDbPerOct = 12)
            ),
            preampDb = -10f
        ),
        AsmrPreset(
            name = "低音增强 (Bass Boost)",
            bandLevels = listOf(840, 906, 463, 64, 4, -6, -28, -137, -430, -585),
            virtualizerStrength = 500,
            bands = listOf(
                ParametricEqBand(type = "LowCut", frequencyHz = 25f, gainDb = 0f, q = 0.707f, slopeDbPerOct = 12),
                ParametricEqBand(type = "LowShelf", frequencyHz = 120f, gainDb = 10f, q = 0.7f, slopeDbPerOct = 12),
                ParametricEqBand(type = "HighShelf", frequencyHz = 6000f, gainDb = -6f, q = 0.6f, slopeDbPerOct = 12)
            ),
            preampDb = -10f
        ),
        AsmrPreset(
            name = "拍打-清脆 (Tapping-Crisp)",
            bandLevels = listOf(-598, -578, -393, -50, 102, 406, 390, 698, 864, 491),
            virtualizerStrength = 100,
            bands = listOf(
                ParametricEqBand(type = "LowShelf", frequencyHz = 150f, gainDb = -6f, q = 0.7f, slopeDbPerOct = 12),
                ParametricEqBand(type = "Peak", frequencyHz = 1200f, gainDb = 4f, q = 0.9f, slopeDbPerOct = 12),
                ParametricEqBand(type = "Peak", frequencyHz = 6000f, gainDb = 10f, q = 0.8f, slopeDbPerOct = 12),
                ParametricEqBand(type = "HighShelf", frequencyHz = 10000f, gainDb = 4f, q = 0.7f, slopeDbPerOct = 12)
            ),
            preampDb = -12f
        ),
        AsmrPreset(
            name = "拍打-沉闷 (Tapping-Dull)",
            bandLevels = listOf(800, 794, 700, 331, 299, -26, -482, -1083, -1341, -1394),
            virtualizerStrength = 150,
            bands = listOf(
                ParametricEqBand(type = "LowShelf", frequencyHz = 200f, gainDb = 8f, q = 0.7f, slopeDbPerOct = 12),
                ParametricEqBand(type = "Peak", frequencyHz = 500f, gainDb = 3f, q = 1.0f, slopeDbPerOct = 12),
                ParametricEqBand(type = "HighShelf", frequencyHz = 2500f, gainDb = -14f, q = 0.6f, slopeDbPerOct = 12)
            ),
            preampDb = -9f
        ),
        AsmrPreset(
            name = "人声增强 (Vocal)",
            bandLevels = listOf(-1500, -609, -218, -481, -65, 314, 883, 717, 110, -342),
            virtualizerStrength = 0,
            bands = listOf(
                ParametricEqBand(type = "LowCut", frequencyHz = 80f, gainDb = 0f, q = 0.707f, slopeDbPerOct = 12),
                ParametricEqBand(type = "Peak", frequencyHz = 250f, gainDb = -5f, q = 1.0f, slopeDbPerOct = 12),
                ParametricEqBand(type = "Peak", frequencyHz = 2000f, gainDb = 8f, q = 0.8f, slopeDbPerOct = 12),
                ParametricEqBand(type = "Peak", frequencyHz = 4000f, gainDb = 4f, q = 1.2f, slopeDbPerOct = 12),
                ParametricEqBand(type = "HighShelf", frequencyHz = 12000f, gainDb = -4f, q = 0.7f, slopeDbPerOct = 12)
            ),
            preampDb = -10f
        ),
        // 以下为 ASMR 专用预设：bands 为参数均衡（新版使用）；bandLevels 为旧版 10 段兼容值，频段依次为 31/62/125/250/500/1k/2k/4k/8k/16k Hz（单位 0.01 dB）
        // 切掉低频轰鸣和 250Hz 的浑浊，抬 2k–4k，悄悄话和气声更清楚
        AsmrPreset(
            name = "耳语清晰 (Whisper Clarity)",
            bandLevels = listOf(-1185, -307, -177, -494, -125, 91, 491, 610, 211, 303),
            bands = listOf(
                ParametricEqBand(type = "LowCut", frequencyHz = 60f, gainDb = 0f, q = 0.707f, slopeDbPerOct = 12),
                ParametricEqBand(type = "Peak", frequencyHz = 250f, gainDb = -5f, q = 1.0f, slopeDbPerOct = 12),
                ParametricEqBand(type = "Peak", frequencyHz = 3000f, gainDb = 8f, q = 0.9f, slopeDbPerOct = 12),
                ParametricEqBand(type = "HighShelf", frequencyHz = 10000f, gainDb = 3f, q = 0.7f, slopeDbPerOct = 12)
            ),
            preampDb = -9f
        ),
        // 抬 4k–16k，掏耳、刷子、摩擦声更细更酥
        AsmrPreset(
            name = "掏耳酥麻 (Ear Cleaning Tingle)",
            bandLevels = listOf(-4, -16, -64, -247, -350, -95, 23, 230, 709, 974),
            bands = listOf(
                ParametricEqBand(type = "Peak", frequencyHz = 400f, gainDb = -4f, q = 0.8f, slopeDbPerOct = 12),
                ParametricEqBand(type = "HighShelf", frequencyHz = 6000f, gainDb = 10f, q = 0.6f, slopeDbPerOct = 12)
            ),
            preampDb = -10f
        ),
        // 舔耳：切掉口腔低频闷响，压 250Hz 浑浊和 7.5kHz 的刺，抬 4.5kHz 湿润细节和 11kHz 以上空气感
        AsmrPreset(
            name = "舔耳 (Ear Licking)",
            bandLevels = listOf(-1500, -619, -257, -610, -214, -199, -92, 676, -113, 577),
            bands = listOf(
                ParametricEqBand(type = "LowCut", frequencyHz = 80f, gainDb = 0f, q = 0.707f, slopeDbPerOct = 12),
                ParametricEqBand(type = "Peak", frequencyHz = 250f, gainDb = -6f, q = 1.0f, slopeDbPerOct = 12),
                ParametricEqBand(type = "Peak", frequencyHz = 1500f, gainDb = -4f, q = 1.2f, slopeDbPerOct = 12),
                ParametricEqBand(type = "Peak", frequencyHz = 4500f, gainDb = 8f, q = 1.0f, slopeDbPerOct = 12),
                ParametricEqBand(type = "Peak", frequencyHz = 7500f, gainDb = -6f, q = 3.0f, slopeDbPerOct = 12),
                ParametricEqBand(type = "HighShelf", frequencyHz = 11000f, gainDb = 6f, q = 0.7f, slopeDbPerOct = 12)
            ),
            preampDb = -9f
        ),
        // 低频厚一点、高频柔一点，长时间听不累
        AsmrPreset(
            name = "温暖助眠 (Warm Sleep)",
            bandLevels = listOf(698, 676, 464, 88, 2, -24, -116, -450, -798, -891),
            bands = listOf(
                ParametricEqBand(type = "LowShelf", frequencyHz = 150f, gainDb = 7f, q = 0.7f, slopeDbPerOct = 12),
                ParametricEqBand(type = "HighShelf", frequencyHz = 4000f, gainDb = -9f, q = 0.6f, slopeDbPerOct = 12)
            ),
            preampDb = -7f
        ),
        // 压低 8k 以上的嘶嘶底噪，顺带去掉一点电流/空调低频
        AsmrPreset(
            name = "去底噪 (De-hiss)",
            bandLevels = listOf(-273, -23, -1, 0, 0, -1, -8, -62, -548, -1461),
            bands = listOf(
                ParametricEqBand(type = "LowCut", frequencyHz = 30f, gainDb = 0f, q = 0.707f, slopeDbPerOct = 12),
                ParametricEqBand(type = "HighShelf", frequencyHz = 9000f, gainDb = -12f, q = 0.7f, slopeDbPerOct = 12),
                ParametricEqBand(type = "Peak", frequencyHz = 14000f, gainDb = -4f, q = 1.0f, slopeDbPerOct = 12)
            ),
            preampDb = 0f
        ),
        // 大幅切掉 115Hz 以下：碰麦、手持、空调、车声
        AsmrPreset(
            name = "去低频轰鸣 (De-rumble)",
            bandLevels = listOf(-1500, -1500, -136, 0, 0, 0, 0, 0, 0, 0),
            bands = listOf(
                ParametricEqBand(type = "LowCut", frequencyHz = 115f, gainDb = 0f, q = 0.707f, slopeDbPerOct = 36)
            ),
            preampDb = 0f
        ),
        // 抬 62–250Hz 的近讲感和一点临场感，像贴着耳朵说话
        AsmrPreset(
            name = "贴耳近距离 (Close-up)",
            bandLevels = listOf(76, 309, 789, 242, -52, -360, -4, 475, 95, 8),
            bands = listOf(
                ParametricEqBand(type = "Peak", frequencyHz = 120f, gainDb = 8f, q = 0.9f, slopeDbPerOct = 12),
                ParametricEqBand(type = "Peak", frequencyHz = 1000f, gainDb = -4f, q = 1.0f, slopeDbPerOct = 12),
                ParametricEqBand(type = "Peak", frequencyHz = 4000f, gainDb = 5f, q = 1.2f, slopeDbPerOct = 12)
            ),
            preampDb = -8f
        ),
        // 小音量时补回听不清的高低频（等响补偿）
        AsmrPreset(
            name = "夜间小音量 (Night Low Volume)",
            bandLevels = listOf(888, 767, 277, 29, 3, 1, 3, 37, 350, 689),
            bands = listOf(
                ParametricEqBand(type = "LowShelf", frequencyHz = 100f, gainDb = 9f, q = 0.7f, slopeDbPerOct = 12),
                ParametricEqBand(type = "HighShelf", frequencyHz = 8000f, gainDb = 7f, q = 0.7f, slopeDbPerOct = 12)
            ),
            preampDb = -9f
        )
    )

    fun decodeCustomPresets(json: String?): List<AsmrPreset> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val type = object : TypeToken<List<AsmrPreset>>() {}.type
            gson.fromJson(json, type)
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun encodeCustomPresets(presets: List<AsmrPreset>): String {
        return gson.toJson(presets)
    }
}
