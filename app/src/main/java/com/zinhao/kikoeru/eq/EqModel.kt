package com.zinhao.kikoeru.eq

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.roundToInt

/** 一个均衡频段：中心频率（Hz）和增益（dB）。 */
data class EqBand(val freq: Float, val gain: Float)

/**
 * 一套完整的均衡设置。
 *
 * @param preampDb   前级增益，提升频段较多时调低可以避免削波
 * @param balance    左右平衡，-1 = 只听左边，0 = 居中，1 = 只听右边
 * @param limiterOn  防爆音限幅器，突然很响的声音（拍手、敲击、麦克风碰撞）会被压住
 * @param limiterThresholdDb 限幅器阈值
 */
data class EqPreset(
    val name: String,
    val bands: List<EqBand>,
    val preampDb: Float = 0f,
    val balance: Float = 0f,
    val limiterOn: Boolean = false,
    val limiterThresholdDb: Float = -3f,
    val builtIn: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("bands", JSONArray().apply {
            bands.forEach { put(JSONObject().put("f", it.freq.toDouble()).put("g", it.gain.toDouble())) }
        })
        put("preamp", preampDb.toDouble())
        put("balance", balance.toDouble())
        put("limiter", limiterOn)
        put("limiterTh", limiterThresholdDb.toDouble())
    }

    /** 两套设置的声音是否一样（不比较名字）。 */
    fun sameSoundAs(other: EqPreset): Boolean {
        if (bands.size != other.bands.size) return false
        val eq = { a: Float, b: Float -> abs(a - b) < 0.01f }
        return bands.zip(other.bands).all { (a, b) -> eq(a.freq, b.freq) && eq(a.gain, b.gain) } &&
            eq(preampDb, other.preampDb) && eq(balance, other.balance) &&
            limiterOn == other.limiterOn && eq(limiterThresholdDb, other.limiterThresholdDb)
    }

    companion object {
        const val MIN_GAIN = -15f
        const val MAX_GAIN = 15f
        const val MIN_FREQ = 20f
        const val MAX_FREQ = 20000f
        const val MAX_BANDS = 16

        fun fromJson(o: JSONObject, builtIn: Boolean = false): EqPreset {
            val arr = o.optJSONArray("bands") ?: JSONArray()
            val bands = (0 until arr.length()).map {
                val b = arr.getJSONObject(it)
                EqBand(b.getDouble("f").toFloat(), b.getDouble("g").toFloat())
            }
            return EqPreset(
                name = o.optString("name", "未命名"),
                bands = bands.sortedBy { it.freq },
                preampDb = o.optDouble("preamp", 0.0).toFloat(),
                balance = o.optDouble("balance", 0.0).toFloat(),
                limiterOn = o.optBoolean("limiter", false),
                limiterThresholdDb = o.optDouble("limiterTh", -3.0).toFloat(),
                builtIn = builtIn,
            )
        }

        /** 标准 10 段中心频率。 */
        val TEN_BANDS = floatArrayOf(32f, 64f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)

        private fun tenBand(
            name: String,
            vararg gains: Float,
            preamp: Float = 0f,
            limiter: Boolean = false,
        ) = EqPreset(
            name = name,
            bands = TEN_BANDS.mapIndexed { i, f -> EqBand(f, gains[i]) },
            preampDb = preamp,
            limiterOn = limiter,
            builtIn = true,
        )

        /**
         * 为 ASMR 调的内置预设。频段依次是
         * 32 / 64 / 125 / 250 / 500 / 1k / 2k / 4k / 8k / 16k Hz。
         */
        val BUILT_IN: List<EqPreset> = listOf(
            tenBand("原声", 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
            // 切掉低频轰鸣和 250Hz 左右的浑浊，抬 2k–4k 的齿音/气声，悄悄话更清楚
            tenBand("耳语清晰", -3f, -2f, -1f, -1.5f, 0f, 1f, 2.5f, 3f, 2f, 0f, preamp = -2f, limiter = true),
            // 抬 4k–16k，掏耳、刷子、摩擦声更“酥”
            tenBand("掏耳酥麻", 0f, 0f, -1f, -1f, -1f, 0f, 1f, 3f, 4.5f, 5f, preamp = -3f, limiter = true),
            // 低频厚一点、高频柔一点，适合睡前长时间听
            tenBand("温暖助眠", 3f, 3f, 2f, 1f, 0f, -0.5f, -1.5f, -2.5f, -3.5f, -4f, preamp = -2f),
            // 压 8k 以上的底噪/嘶嘶声，低频顺便去掉一点电流和空调声
            tenBand("去底噪", -4f, -2f, 0f, 0f, 0f, 0f, 0f, -1.5f, -4f, -7f),
            // 去掉碰麦、手持、空调等低频轰鸣
            tenBand("去低频轰鸣", -10f, -6f, -2f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
            // 近距离贴耳感：抬 64–250Hz 的近讲效应和一点临场感
            tenBand("贴耳近距离", 0f, 1.5f, 2.5f, 2f, 0f, -1f, 0f, 1.5f, 1f, 0f, preamp = -2f, limiter = true),
            // 小音量时耳朵对高低频不敏感，做等响补偿，并打开防爆音
            tenBand("夜间小音量", 4f, 3f, 1f, 0f, 0f, 0f, 0f, 1f, 2f, 3f, preamp = -3f, limiter = true),
        )

        val FLAT: EqPreset get() = BUILT_IN.first()

        /** 内置预设的说明，显示在预设列表下面。 */
        val DESCRIPTIONS = mapOf(
            "原声" to "不做任何处理。",
            "耳语清晰" to "切掉低频轰鸣和 250Hz 的浑浊，抬高 2k–4k，悄悄话和气声更清楚。",
            "掏耳酥麻" to "抬高 4k–16k，掏耳、刷子、摩擦、咀嚼声更细更酥。",
            "温暖助眠" to "低频厚一点、高频柔一点，长时间听不累，适合睡前。",
            "去底噪" to "压低 8k 以上的嘶嘶底噪，顺便去掉一点低频电流/空调声。",
            "去低频轰鸣" to "大幅切掉 80Hz 以下，碰麦、手持、空调、楼下车声都会小很多。",
            "贴耳近距离" to "抬高 64–250Hz 的近讲感和一点临场感，像贴着耳朵说话。",
            "夜间小音量" to "小音量时补回听不清的高低频，并打开防爆音。",
        )

        fun formatFreq(f: Float): String =
            if (f >= 1000f) {
                val k = f / 1000f
                if (abs(k - k.roundToInt()) < 0.05f) "${k.roundToInt()}k" else String.format("%.1fk", k)
            } else "${f.roundToInt()}"

        fun formatGain(g: Float): String = (if (g > 0) "+" else "") + String.format("%.1f", g)
    }
}
