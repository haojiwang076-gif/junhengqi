package com.zinhao.kikoeru.eq

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.DynamicsProcessing
import android.util.Log
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 把 [EqStore] 里的设置应用到播放器的音频会话上。
 *
 * 用的是 Android 9 起自带的 [DynamicsProcessing]：
 * - 前置均衡（preEq）：频段数量和频率都可以随意设置
 * - 输入增益：前级增益 + 左右平衡
 * - 限幅器：防止突然的大声（敲击、碰麦）刺耳
 *
 * 设置一改（SharedPreferences 变化）就会实时生效，不用重新播放。
 */
class AsmrEqualizer(context: Context) : SharedPreferences.OnSharedPreferenceChangeListener {
    enum class Status { OFF, ON, UNSUPPORTED }

    private val store = EqStore(context)
    private var sessionId = 0
    private var dp: DynamicsProcessing? = null
    private var bandCount = -1

    init {
        store.prefs.registerOnSharedPreferenceChangeListener(this)
    }

    /** 绑定到 ExoPlayer 的音频会话；会话 id 变化时再调一次。 */
    fun attach(audioSessionId: Int) {
        if (audioSessionId == sessionId && dp != null) return
        releaseEffect()
        sessionId = audioSessionId
        apply()
    }

    fun release() {
        store.prefs.unregisterOnSharedPreferenceChangeListener(this)
        releaseEffect()
        sessionId = 0
    }

    override fun onSharedPreferenceChanged(prefs: SharedPreferences?, key: String?) {
        apply()
    }

    private fun apply() {
        if (sessionId == 0) return
        if (!store.enabled) {
            // 关掉时直接释放，保证和原声完全一样
            releaseEffect()
            status = Status.OFF
            return
        }
        val preset = store.current
        val bands = preset.bands.sortedBy { it.freq }.ifEmpty { listOf(EqBand(1000f, 0f)) }
        try {
            var effect = dp
            if (effect == null || bandCount != bands.size) {
                releaseEffect()
                effect = createEffect(bands.size)
                dp = effect
                bandCount = bands.size
            }

            val eq = DynamicsProcessing.Eq(true, true, bands.size)
            bandEdges(bands).forEachIndexed { i, cutoff ->
                eq.setBand(i, DynamicsProcessing.EqBand(true, cutoff, bands[i].gain))
            }
            effect.setPreEqAllChannelsTo(eq)

            val (left, right) = channelGains(preset.preampDb, preset.balance)
            effect.setInputGainbyChannel(0, left)
            effect.setInputGainbyChannel(1, right)

            effect.setLimiterAllChannelsTo(
                DynamicsProcessing.Limiter(
                    true, preset.limiterOn, 0,
                    1f,    // attack ms：要快，才能压住突然的敲击声
                    80f,   // release ms
                    10f,   // ratio
                    preset.limiterThresholdDb,
                    0f,
                )
            )
            effect.enabled = true
            status = Status.ON
        } catch (e: Exception) {
            // 部分机型/ROM 不支持 DynamicsProcessing，不能影响正常播放
            Log.w(TAG, "apply equalizer failed", e)
            releaseEffect()
            status = Status.UNSUPPORTED
        }
    }

    private fun createEffect(bands: Int): DynamicsProcessing {
        val config = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            CHANNELS,
            true, bands,   // preEq
            false, 0,      // 多段压缩：不用
            false, 0,      // postEq：不用
            true,          // limiter
        ).setPreferredFrameDuration(10f).build()
        return DynamicsProcessing(0, sessionId, config)
    }

    private fun releaseEffect() {
        try {
            dp?.release()
        } catch (_: Exception) {
        }
        dp = null
        bandCount = -1
    }

    companion object {
        private const val TAG = "AsmrEqualizer"
        private const val CHANNELS = 2

        /** 最近一次应用的结果，给设置界面显示状态用。 */
        @Volatile
        var status: Status = Status.OFF
            private set

        /**
         * DynamicsProcessing 的每个 EqBand 作用于“上一个截止频率到本截止频率”之间，
         * 所以把用户填的中心频率换成相邻两个中心频率的几何中点作为截止频率。
         */
        fun bandEdges(bands: List<EqBand>): List<Float> {
            val edges = ArrayList<Float>(bands.size)
            for (i in bands.indices) {
                val edge = if (i == bands.lastIndex) {
                    max(EqPreset.MAX_FREQ, bands[i].freq * 1.1f)
                } else {
                    sqrt(bands[i].freq * bands[i + 1].freq)
                }
                // 截止频率必须严格递增
                edges.add(if (edges.isNotEmpty() && edge <= edges.last()) edges.last() + 1f else edge)
            }
            return edges
        }

        /** 前级增益 + 左右平衡 → 左右声道各自的输入增益（dB）。 */
        fun channelGains(preampDb: Float, balance: Float): Pair<Float, Float> {
            val b = balance.coerceIn(-1f, 1f)
            fun atten(amount: Float): Float =
                if (amount <= 0f) 0f else max(-60f, 20f * log10(max(1e-3f, 1f - amount)))
            val left = preampDb + atten(max(0f, b))      // 偏右时压低左声道
            val right = preampDb + atten(max(0f, -b))    // 偏左时压低右声道
            return min(left, 24f) to min(right, 24f)
        }
    }
}
