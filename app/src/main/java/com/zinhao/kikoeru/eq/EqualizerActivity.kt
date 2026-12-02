package com.zinhao.kikoeru.eq

import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.graphics.Insets
import com.google.android.material.chip.Chip
import com.google.android.material.slider.Slider
import com.zinhao.kikoeru.BaseActivity
import com.zinhao.kikoeru.R
import com.zinhao.kikoeru.databinding.ActivityEqualizerBinding
import kotlin.math.abs
import kotlin.math.roundToInt

/** ASMR 均衡器设置页：预设、频段增益、前级增益、左右平衡、防爆音。 */
class EqualizerActivity : BaseActivity() {
    private lateinit var binding: ActivityEqualizerBinding
    private lateinit var store: EqStore
    private lateinit var preset: EqPreset

    /** 程序更新控件时不要把变化当成用户操作写回去。 */
    private var updatingUi = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityEqualizerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setTitle(R.string.eq_title)
        setSafeArea(binding.appBarLayout, object : InsetReady {
            override fun onInsetReady(insets: Insets) {
                binding.content.setPadding(
                    binding.content.paddingLeft + insets.left, binding.content.paddingTop,
                    binding.content.paddingRight + insets.right, binding.content.paddingBottom + insets.bottom,
                )
            }
        })

        store = EqStore(this)
        preset = store.current
        binding.curve.accentColor = ContextCompat.getColor(this, R.color.main_color)

        binding.swEnable.isChecked = store.enabled
        binding.swEnable.setOnCheckedChangeListener { _, checked ->
            store.enabled = checked
            refreshStatus()
        }

        binding.btAddBand.setOnClickListener { addBand() }
        binding.btReset.setOnClickListener { selectPreset(EqPreset.FLAT) }
        binding.btSave.setOnClickListener { showSaveDialog() }

        binding.slPreamp.addOnChangeListener { _, value, fromUser ->
            if (fromUser && !updatingUi) update(preset.copy(preampDb = value), rebuildBands = false)
            binding.tvPreamp.text = getString(R.string.eq_preamp, EqPreset.formatGain(value))
        }
        binding.slBalance.addOnChangeListener { _, value, fromUser ->
            if (fromUser && !updatingUi) update(preset.copy(balance = value / 100f), rebuildBands = false)
            updateBalanceLabel(value.roundToInt())
        }
        binding.swLimiter.setOnCheckedChangeListener { _, checked ->
            if (!updatingUi) update(preset.copy(limiterOn = checked), rebuildBands = false)
            binding.slLimiter.isEnabled = checked
        }
        binding.slLimiter.addOnChangeListener { _, value, fromUser ->
            if (fromUser && !updatingUi) update(preset.copy(limiterThresholdDb = value), rebuildBands = false)
            binding.tvLimiter.text = getString(R.string.eq_limiter_threshold, value.roundToInt())
        }

        rebuildPresetChips()
        renderAll()
    }

    override fun onResume() {
        super.onResume()
        // 播放服务应用设置是异步的，回到页面时刷新一下状态
        binding.root.postDelayed({ refreshStatus() }, 300)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    // ---------------- 状态 ----------------

    private fun update(newPreset: EqPreset, rebuildBands: Boolean) {
        preset = newPreset.copy(bands = newPreset.bands.sortedBy { it.freq })
        store.current = preset
        binding.curve.setPreset(preset)
        if (rebuildBands) renderBands()
        syncChipSelection()
        binding.root.postDelayed({ refreshStatus() }, 200)
    }

    private fun selectPreset(p: EqPreset) {
        preset = p.copy(builtIn = false)
        store.current = preset
        if (!store.enabled && p.name != EqPreset.FLAT.name) {
            // 选了预设就顺手打开，避免“怎么没效果”
            store.enabled = true
            binding.swEnable.isChecked = true
        }
        renderAll()
    }

    private fun renderAll() {
        updatingUi = true
        binding.curve.setPreset(preset)
        binding.slPreamp.value = preset.preampDb.coerceIn(binding.slPreamp.valueFrom, binding.slPreamp.valueTo)
            .let { (it * 2).roundToInt() / 2f }
        binding.tvPreamp.text = getString(R.string.eq_preamp, EqPreset.formatGain(binding.slPreamp.value))
        val balance = (preset.balance * 100f / 5f).roundToInt() * 5f
        binding.slBalance.value = balance.coerceIn(-100f, 100f)
        updateBalanceLabel(balance.roundToInt())
        binding.swLimiter.isChecked = preset.limiterOn
        binding.slLimiter.isEnabled = preset.limiterOn
        binding.slLimiter.value = preset.limiterThresholdDb.roundToInt().toFloat().coerceIn(-24f, 0f)
        binding.tvLimiter.text = getString(R.string.eq_limiter_threshold, binding.slLimiter.value.roundToInt())
        renderBands()
        syncChipSelection()
        refreshStatus()
        updatingUi = false
    }

    private fun refreshStatus() {
        if (isFinishing) return
        binding.tvStatus.setText(
            when {
                !store.enabled -> R.string.eq_status_off
                AsmrEqualizer.status == AsmrEqualizer.Status.ON -> R.string.eq_status_on
                AsmrEqualizer.status == AsmrEqualizer.Status.UNSUPPORTED -> R.string.eq_status_unsupported
                else -> R.string.eq_status_pending
            }
        )
    }

    private fun updateBalanceLabel(v: Int) {
        binding.tvBalance.text = when {
            v < 0 -> getString(R.string.eq_balance_left, -v)
            v > 0 -> getString(R.string.eq_balance_right, v)
            else -> getString(R.string.eq_balance_center)
        }
    }

    // ---------------- 预设 ----------------

    private fun rebuildPresetChips() {
        val group = binding.presetGroup
        group.removeAllViews()
        for (p in store.allPresets()) {
            val chip = Chip(this).apply {
                text = p.name
                isCheckable = true
                isCheckedIconVisible = false
                tag = p
                setOnClickListener {
                    selectPreset(p)
                }
                if (!p.builtIn) {
                    setOnLongClickListener {
                        confirmDelete(p)
                        true
                    }
                }
            }
            group.addView(chip)
        }
        syncChipSelection()
    }

    private fun syncChipSelection() {
        var matched: EqPreset? = null
        for (i in 0 until binding.presetGroup.childCount) {
            val chip = binding.presetGroup.getChildAt(i) as Chip
            val p = chip.tag as EqPreset
            val same = matched == null && p.sameSoundAs(preset)
            chip.isChecked = same
            if (same) matched = p
        }
        binding.tvPresetDesc.text = when {
            matched == null -> getString(R.string.eq_custom)
            matched.builtIn -> EqPreset.DESCRIPTIONS[matched.name] ?: ""
            else -> matched.name
        }
    }

    private fun showSaveDialog() {
        val input = EditText(this).apply {
            hint = getString(R.string.eq_save_hint)
            setSingleLine()
            val current = binding.presetGroup.let { g ->
                (0 until g.childCount).map { g.getChildAt(it) as Chip }
                    .firstOrNull { it.isChecked }?.tag as? EqPreset
            }
            if (current != null && !current.builtIn) setText(current.name)
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.eq_save_title)
            .setView(wrapDialogView(input))
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val name = input.text.toString().trim()
                when {
                    name.isEmpty() -> Unit
                    EqPreset.BUILT_IN.any { it.name == name } ->
                        Toast.makeText(this, R.string.eq_save_builtin_name, Toast.LENGTH_SHORT).show()
                    else -> {
                        store.saveCustom(preset.copy(name = name))
                        preset = preset.copy(name = name)
                        store.current = preset
                        rebuildPresetChips()
                        Toast.makeText(this, getString(R.string.eq_saved, name), Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun confirmDelete(p: EqPreset) {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.eq_delete_title, p.name))
            .setPositiveButton(android.R.string.ok) { _, _ ->
                store.deleteCustom(p.name)
                rebuildPresetChips()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // ---------------- 频段 ----------------

    private fun renderBands() {
        val container = binding.bandContainer
        container.removeAllViews()
        preset.bands.forEachIndexed { index, band -> container.addView(makeBandRow(index, band)) }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).roundToInt()

    private fun makeBandRow(index: Int, band: EqBand): View {
        val white = ContextCompat.getColor(this, R.color.white)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48))
        }
        val freqText = TextView(this).apply {
            text = "${EqPreset.formatFreq(band.freq)}Hz"
            setTextColor(ContextCompat.getColor(this@EqualizerActivity, R.color.main_color))
            textSize = 14f
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, dp(4), 0)
            setOnClickListener { editFrequency(index) }
        }
        row.addView(freqText, LinearLayout.LayoutParams(dp(56), ViewGroup.LayoutParams.MATCH_PARENT))

        val gainText = TextView(this).apply {
            text = EqPreset.formatGain(band.gain)
            setTextColor(white)
            textSize = 13f
            gravity = Gravity.CENTER_VERTICAL or Gravity.END
        }
        val slider = Slider(this).apply {
            valueFrom = EqPreset.MIN_GAIN
            valueTo = EqPreset.MAX_GAIN
            stepSize = 0.5f
            value = ((band.gain.coerceIn(EqPreset.MIN_GAIN, EqPreset.MAX_GAIN)) * 2).roundToInt() / 2f
            labelBehavior = com.google.android.material.slider.LabelFormatter.LABEL_GONE
            addOnChangeListener { _, v, fromUser ->
                gainText.text = EqPreset.formatGain(v)
                if (fromUser) {
                    val bands = preset.bands.toMutableList()
                    if (index < bands.size) {
                        bands[index] = bands[index].copy(gain = v)
                        update(preset.copy(bands = bands), rebuildBands = false)
                    }
                }
            }
        }
        row.addView(slider, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(gainText, LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.MATCH_PARENT))

        val remove = ImageButton(this).apply {
            setImageResource(R.drawable.ic_baseline_close_24)
            setColorFilter(white)
            background = null
            contentDescription = "remove"
            isEnabled = preset.bands.size > 1
            alpha = if (isEnabled) 1f else 0.3f
            setOnClickListener {
                val bands = preset.bands.toMutableList()
                if (bands.size > 1 && index < bands.size) {
                    bands.removeAt(index)
                    update(preset.copy(bands = bands), rebuildBands = true)
                }
            }
        }
        row.addView(remove, LinearLayout.LayoutParams(dp(40), dp(40)))
        return row
    }

    private fun addBand() {
        if (preset.bands.size >= EqPreset.MAX_BANDS) {
            Toast.makeText(this, getString(R.string.eq_max_bands, EqPreset.MAX_BANDS), Toast.LENGTH_SHORT).show()
            return
        }
        // 在两个相邻频段间隔最大的地方插一个新频段
        val sorted = preset.bands.sortedBy { it.freq }
        val newFreq = if (sorted.size < 2) {
            if (sorted.isEmpty()) 1000f else (sorted[0].freq * 2f).coerceAtMost(EqPreset.MAX_FREQ)
        } else {
            val i = (0 until sorted.lastIndex).maxBy { sorted[it + 1].freq / sorted[it].freq }
            kotlin.math.sqrt(sorted[i].freq * sorted[i + 1].freq)
        }
        val freq = roundFreq(newFreq)
        if (!isFreqValid(freq, -1)) {
            Toast.makeText(this, R.string.eq_freq_invalid, Toast.LENGTH_SHORT).show()
            return
        }
        update(preset.copy(bands = preset.bands + EqBand(freq, 0f)), rebuildBands = true)
    }

    private fun editFrequency(index: Int) {
        val band = preset.bands.getOrNull(index) ?: return
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(band.freq.roundToInt().toString())
            setSelectAllOnFocus(true)
        }
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.eq_freq_title, EqPreset.MIN_FREQ.toInt(), EqPreset.MAX_FREQ.toInt()))
            .setView(wrapDialogView(input))
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val f = input.text.toString().toFloatOrNull()
                if (f == null || !isFreqValid(f, index)) {
                    Toast.makeText(this, R.string.eq_freq_invalid, Toast.LENGTH_SHORT).show()
                } else {
                    val bands = preset.bands.toMutableList()
                    bands[index] = band.copy(freq = f)
                    update(preset.copy(bands = bands), rebuildBands = true)
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** 频率要在 20–20000Hz，且和其他频段至少差 1/12 倍频程左右。 */
    private fun isFreqValid(f: Float, exceptIndex: Int): Boolean {
        if (f < EqPreset.MIN_FREQ || f > EqPreset.MAX_FREQ) return false
        return preset.bands.withIndex().none { (i, b) ->
            i != exceptIndex && abs(b.freq - f) / minOf(b.freq, f) < 0.06f
        }
    }

    private fun roundFreq(f: Float): Float = when {
        f < 100f -> f.roundToInt().toFloat()
        f < 1000f -> (f / 10f).roundToInt() * 10f
        else -> (f / 100f).roundToInt() * 100f
    }

    private fun wrapDialogView(v: View): View = FrameLayout(this).apply {
        setPadding(dp(20), dp(8), dp(20), 0)
        addView(v)
    }
}
