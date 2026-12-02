package com.asmr.player.data.settings

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class AsmrPreset(
    val name: String,
    val bandLevels: List<Int>,
    val virtualizerStrength: Int = 0,
    val isCustom: Boolean = false
)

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
            bandLevels = listOf(-400, -300, -200, -100, 0, 200, 400, 700, 900, 800),
            virtualizerStrength = 200
        ),
        AsmrPreset(
            name = "低音增强 (Bass Boost)",
            bandLevels = listOf(300, 250, 200, 150, 100, 0, -100, -250, -400, -500),
            virtualizerStrength = 500
        ),
        AsmrPreset(
            name = "拍打-清脆 (Tapping-Crisp)",
            bandLevels = listOf(-300, -200, -100, 0, 150, 300, 650, 900, 1000, 800),
            virtualizerStrength = 100
        ),
        AsmrPreset(
            name = "拍打-沉闷 (Tapping-Dull)",
            bandLevels = listOf(400, 500, 600, 400, 150, -200, -500, -800, -1100, -1200),
            virtualizerStrength = 150
        ),
        AsmrPreset(
            name = "人声增强 (Vocal)",
            bandLevels = listOf(-300, -200, -100, 100, 300, 700, 900, 650, 200, -150),
            virtualizerStrength = 0
        ),
        // 以下为 ASMR 专用预设，频段依次为 31/62/125/250/500/1k/2k/4k/8k/16k Hz（单位 0.01 dB）
        // 切掉低频轰鸣和 250Hz 的浑浊，抬 2k–4k，悄悄话和气声更清楚
        AsmrPreset(
            name = "耳语清晰 (Whisper Clarity)",
            bandLevels = listOf(-300, -200, -100, -150, 0, 100, 250, 300, 200, 0)
        ),
        // 抬 4k–16k，掏耳、刷子、摩擦声更细更酥
        AsmrPreset(
            name = "掏耳酥麻 (Ear Cleaning Tingle)",
            bandLevels = listOf(0, 0, -100, -100, -100, 0, 100, 300, 450, 500)
        ),
        // 低频厚一点、高频柔一点，长时间听不累
        AsmrPreset(
            name = "温暖助眠 (Warm Sleep)",
            bandLevels = listOf(300, 300, 200, 100, 0, -50, -150, -250, -350, -400)
        ),
        // 压低 8k 以上的嘶嘶底噪，顺带去掉一点电流/空调低频
        AsmrPreset(
            name = "去底噪 (De-hiss)",
            bandLevels = listOf(-400, -200, 0, 0, 0, 0, 0, -150, -400, -700)
        ),
        // 大幅切掉 80Hz 以下：碰麦、手持、空调、车声
        AsmrPreset(
            name = "去低频轰鸣 (De-rumble)",
            bandLevels = listOf(-1000, -600, -200, 0, 0, 0, 0, 0, 0, 0)
        ),
        // 抬 62–250Hz 的近讲感和一点临场感，像贴着耳朵说话
        AsmrPreset(
            name = "贴耳近距离 (Close-up)",
            bandLevels = listOf(0, 150, 250, 200, 0, -100, 0, 150, 100, 0)
        ),
        // 小音量时补回听不清的高低频（等响补偿）
        AsmrPreset(
            name = "夜间小音量 (Night Low Volume)",
            bandLevels = listOf(400, 300, 100, 0, 0, 0, 0, 100, 200, 300)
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
