package com.asmr.player.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.asmr.player.R
import com.asmr.player.data.settings.ParametricChannel
import com.asmr.player.data.settings.ParametricEq
import com.asmr.player.data.settings.ParametricEqBand
import com.asmr.player.data.settings.ParametricFilterType
import com.asmr.player.i18n.appString
import com.asmr.player.ui.theme.AsmrTheme
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val CURVE_MIN_HZ = 20.0
private const val CURVE_MAX_HZ = 20000.0
private val BandColors = listOf(
    Color(0xFFEF5350), Color(0xFFFFA726), Color(0xFFFFEE58), Color(0xFF9CCC65),
    Color(0xFF26C6DA), Color(0xFF42A5F5), Color(0xFF7E57C2), Color(0xFFEC407A),
)

internal fun bandColor(index: Int): Color = BandColors[index % BandColors.size]

internal fun formatHz(f: Float): String =
    if (f >= 1000f) {
        val k = f / 1000f
        if (abs(k - k.roundToInt()) < 0.005f) "${k.roundToInt()}k" else String.format(Locale.US, "%.2fk", k).trimEnd('0').trimEnd('.') + ""
    } else {
        if (abs(f - f.roundToInt()) < 0.05f) "${f.roundToInt()}" else String.format(Locale.US, "%.1f", f)
    }

internal fun formatDb(v: Float): String = (if (v > 0.049f) "+" else "") + String.format(Locale.US, "%.1f", v)

internal fun filterTypeLabel(type: ParametricFilterType): String = when (type) {
    ParametricFilterType.Peak -> appString(R.string.peq_type_peak)
    ParametricFilterType.LowShelf -> appString(R.string.peq_type_low_shelf)
    ParametricFilterType.HighShelf -> appString(R.string.peq_type_high_shelf)
    ParametricFilterType.LowCut -> appString(R.string.peq_type_low_cut)
    ParametricFilterType.HighCut -> appString(R.string.peq_type_high_cut)
    ParametricFilterType.Notch -> appString(R.string.peq_type_notch)
    ParametricFilterType.BandPass -> appString(R.string.peq_type_band_pass)
    ParametricFilterType.AllPass -> appString(R.string.peq_type_all_pass)
}

private fun channelLabel(channel: ParametricChannel): String = when (channel) {
    ParametricChannel.Both -> appString(R.string.peq_channel_both)
    ParametricChannel.Left -> appString(R.string.peq_channel_left)
    ParametricChannel.Right -> appString(R.string.peq_channel_right)
}

// 对数映射：滑块 0..1 ↔ 数值
private fun toLog(value: Float, min: Float, max: Float): Float =
    (ln(value.coerceIn(min, max) / min) / ln(max / min)).toFloat()

private fun fromLog(pos: Float, min: Float, max: Float): Float =
    (min * (max / min).toDouble().pow(pos.coerceIn(0f, 1f).toDouble())).toFloat()

private fun roundFreq(f: Float): Float = when {
    f < 100f -> (f * 10f).roundToInt() / 10f
    f < 1000f -> f.roundToInt().toFloat()
    f < 10000f -> (f / 10f).roundToInt() * 10f
    else -> (f / 100f).roundToInt() * 100f
}

private fun roundQ(q: Float): Float = (q * 100f).roundToInt() / 100f

/** 新增频段的默认频率：取现有频段之间（对数上）最大空隙的中点。 */
private fun suggestNewFrequency(bands: List<ParametricEqBand>): Float {
    val freqs = (bands.map { it.frequencyHz } + listOf(20f, 20000f)).sorted()
    var best = 1000f
    var bestRatio = 0f
    for (i in 0 until freqs.lastIndex) {
        val ratio = freqs[i + 1] / freqs[i]
        if (ratio > bestRatio) {
            bestRatio = ratio
            best = sqrt(freqs[i] * freqs[i + 1])
        }
    }
    return roundFreq(best)
}

private enum class NumericField { Frequency, Gain, Q, Preamp }

/**
 * 专业参数均衡编辑器：频响曲线 + 前级增益 + 任意数量（最多 20）频段，
 * 每段可调类型、频率、增益、Q、斜率、作用声道、启用/停用。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ParametricEqEditor(
    bands: List<ParametricEqBand>,
    preampDb: Float,
    enabled: Boolean,
    sliderColors: SliderColors,
    onBandsChanged: (List<ParametricEqBand>) -> Unit,
    onPreampChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = AsmrTheme.colorScheme
    var selectedIndex by remember { mutableStateOf(-1) }
    var editing by remember { mutableStateOf<Pair<NumericField, Int>?>(null) }
    var editingText by remember { mutableStateOf("") }

    fun updateBand(index: Int, transform: (ParametricEqBand) -> ParametricEqBand) {
        if (index !in bands.indices) return
        val next = bands.toMutableList()
        next[index] = transform(next[index]).sanitized()
        onBandsChanged(next)
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ParametricEqCurve(
            bands = bands,
            preampDb = preampDb,
            selectedIndex = selectedIndex,
            onSelectBand = { selectedIndex = if (selectedIndex == it) -1 else it },
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
        )

        // 前级增益
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                appString(R.string.peq_preamp),
                style = MaterialTheme.typography.labelMedium,
                color = colorScheme.primary
            )
            Spacer(Modifier.weight(1f))
            Text(
                "${formatDb(preampDb)} dB",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.clickable(enabled = enabled) {
                    editingText = String.format(Locale.US, "%.1f", preampDb)
                    editing = NumericField.Preamp to -1
                }
            )
            TextButton(
                enabled = enabled,
                onClick = { onPreampChanged(ParametricEq.autoPreampDb(bands)) }
            ) { Text(appString(R.string.peq_auto_preamp)) }
        }
        Slider(
            value = preampDb,
            onValueChange = { onPreampChanged((it * 10f).roundToInt() / 10f) },
            valueRange = ParametricEq.MIN_PREAMP_DB..ParametricEq.MAX_PREAMP_DB,
            enabled = enabled,
            colors = sliderColors
        )

        bands.forEachIndexed { index, band ->
            BandCard(
                index = index,
                band = band,
                expanded = selectedIndex == index,
                enabled = enabled,
                sliderColors = sliderColors,
                onToggleExpanded = { selectedIndex = if (selectedIndex == index) -1 else index },
                onChange = { transform -> updateBand(index, transform) },
                onDelete = {
                    val next = bands.toMutableList().also { it.removeAt(index) }
                    selectedIndex = -1
                    onBandsChanged(next)
                },
                onDuplicate = {
                    if (bands.size < ParametricEq.MAX_BANDS) {
                        val next = bands.toMutableList()
                        next.add(index + 1, band.copy(frequencyHz = roundFreq((band.frequencyHz * 1.25f).coerceAtMost(ParametricEq.MAX_FREQ_HZ))))
                        selectedIndex = index + 1
                        onBandsChanged(next)
                    }
                },
                onEditNumber = { field, text ->
                    editingText = text
                    editing = field to index
                }
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = {
                    val next = bands + ParametricEqBand(frequencyHz = suggestNewFrequency(bands))
                    selectedIndex = next.lastIndex
                    onBandsChanged(next)
                },
                enabled = enabled && bands.size < ParametricEq.MAX_BANDS,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(appString(R.string.peq_add_band, bands.size, ParametricEq.MAX_BANDS))
            }
            OutlinedButton(
                onClick = {
                    selectedIndex = -1
                    onBandsChanged(bands.sortedBy { it.frequencyHz })
                },
                enabled = enabled && bands.size > 1,
                shape = RoundedCornerShape(12.dp)
            ) { Text(appString(R.string.peq_sort)) }
        }
    }

    val current = editing
    if (current != null) {
        val (field, index) = current
        val title = when (field) {
            NumericField.Frequency -> appString(R.string.peq_enter_frequency)
            NumericField.Gain -> appString(R.string.peq_enter_gain)
            NumericField.Q -> appString(R.string.peq_enter_q)
            NumericField.Preamp -> appString(R.string.peq_enter_preamp)
        }
        FlatTextFieldDialog(
            message = title,
            value = editingText,
            onValueChange = { editingText = it },
            placeholder = "",
            confirmText = appString(R.string.ui_save),
            confirmEnabled = editingText.trim().replace(',', '.').toFloatOrNull() != null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            onConfirm = {
                val v = editingText.trim().replace(',', '.').toFloatOrNull()
                if (v != null) {
                    when (field) {
                        NumericField.Frequency -> updateBand(index) { it.copy(frequencyHz = v) }
                        NumericField.Gain -> updateBand(index) { it.copy(gainDb = v) }
                        NumericField.Q -> updateBand(index) { it.copy(q = v) }
                        NumericField.Preamp -> onPreampChanged(v.coerceIn(ParametricEq.MIN_PREAMP_DB, ParametricEq.MAX_PREAMP_DB))
                    }
                }
                editing = null
            },
            onDismissRequest = { editing = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BandCard(
    index: Int,
    band: ParametricEqBand,
    expanded: Boolean,
    enabled: Boolean,
    sliderColors: SliderColors,
    onToggleExpanded: () -> Unit,
    onChange: ((ParametricEqBand) -> ParametricEqBand) -> Unit,
    onDelete: () -> Unit,
    onDuplicate: () -> Unit,
    onEditNumber: (NumericField, String) -> Unit,
) {
    val colorScheme = AsmrTheme.colorScheme
    val materialColorScheme = MaterialTheme.colorScheme
    val type = band.filterType
    val color = bandColor(index)
    val active = enabled && band.enabled

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = materialColorScheme.surface.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, if (expanded) color.copy(alpha = 0.8f) else materialColorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            // 概要行
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
            ) {
                Box(
                    Modifier
                        .size(10.dp)
                        .background(if (band.enabled) color else color.copy(alpha = 0.3f), CircleShape)
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "${index + 1}. ${filterTypeLabel(type)}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium
                    )
                    val parts = buildList {
                        add("${formatHz(band.frequencyHz)} Hz")
                        if (type.usesGain) add("${formatDb(band.gainDb)} dB")
                        if (type.usesSlope) add("${band.slopeDbPerOct} dB/oct")
                        if (type.usesQ && !(type.usesSlope && band.slopeDbPerOct != 12)) add("Q ${String.format(Locale.US, "%.2f", band.q)}")
                        if (band.channelTarget != ParametricChannel.Both) add(channelLabel(band.channelTarget))
                    }
                    Text(
                        parts.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.textSecondary
                    )
                }
                Switch(
                    checked = band.enabled,
                    onCheckedChange = { checked -> onChange { it.copy(enabled = checked) } },
                    enabled = enabled,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Icon(
                    if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = colorScheme.textSecondary
                )
            }

            if (expanded) {
                Spacer(Modifier.height(6.dp))
                // 滤波器类型
                Text(appString(R.string.peq_filter_type), style = MaterialTheme.typography.labelSmall, color = colorScheme.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ParametricFilterType.entries.forEach { t ->
                        FilterChip(
                            selected = t == type,
                            onClick = { onChange { it.copy(type = t.name) } },
                            enabled = enabled,
                            label = { Text(filterTypeLabel(t), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                // 频率
                ValueRow(
                    label = appString(R.string.peq_frequency),
                    value = "${formatHz(band.frequencyHz)} Hz",
                    enabled = enabled,
                    onClickValue = { onEditNumber(NumericField.Frequency, band.frequencyHz.roundToInt().toString()) },
                    onMinus = { onChange { it.copy(frequencyHz = roundFreq(it.frequencyHz / 1.0595f)) } }, // 半音
                    onPlus = { onChange { it.copy(frequencyHz = roundFreq(it.frequencyHz * 1.0595f)) } },
                )
                Slider(
                    value = toLog(band.frequencyHz, ParametricEq.MIN_FREQ_HZ, ParametricEq.MAX_FREQ_HZ),
                    onValueChange = { pos ->
                        onChange { it.copy(frequencyHz = roundFreq(fromLog(pos, ParametricEq.MIN_FREQ_HZ, ParametricEq.MAX_FREQ_HZ))) }
                    },
                    enabled = active,
                    colors = sliderColors
                )

                if (type.usesGain) {
                    ValueRow(
                        label = appString(R.string.peq_gain),
                        value = "${formatDb(band.gainDb)} dB",
                        enabled = enabled,
                        onClickValue = { onEditNumber(NumericField.Gain, String.format(Locale.US, "%.1f", band.gainDb)) },
                        onMinus = { onChange { it.copy(gainDb = ((it.gainDb - 0.1f) * 10f).roundToInt() / 10f) } },
                        onPlus = { onChange { it.copy(gainDb = ((it.gainDb + 0.1f) * 10f).roundToInt() / 10f) } },
                    )
                    Slider(
                        value = band.gainDb,
                        onValueChange = { v -> onChange { it.copy(gainDb = (v * 10f).roundToInt() / 10f) } },
                        valueRange = ParametricEq.MIN_GAIN_DB..ParametricEq.MAX_GAIN_DB,
                        enabled = active,
                        colors = sliderColors
                    )
                }

                if (type.usesSlope) {
                    Text(appString(R.string.peq_slope), style = MaterialTheme.typography.labelSmall, color = colorScheme.textSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ParametricEq.SLOPES.forEach { s ->
                            FilterChip(
                                selected = band.slopeDbPerOct == s,
                                onClick = { onChange { it.copy(slopeDbPerOct = s) } },
                                enabled = enabled,
                                label = { Text("$s dB/oct", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                val qAdjustable = type.usesQ && !(type.usesSlope && band.slopeDbPerOct != 12)
                if (qAdjustable) {
                    ValueRow(
                        label = appString(R.string.peq_q),
                        value = String.format(Locale.US, "%.2f", band.q),
                        enabled = enabled,
                        onClickValue = { onEditNumber(NumericField.Q, String.format(Locale.US, "%.2f", band.q)) },
                        onMinus = { onChange { it.copy(q = roundQ(it.q / 1.1f)) } },
                        onPlus = { onChange { it.copy(q = roundQ(it.q * 1.1f)) } },
                    )
                    Slider(
                        value = toLog(band.q, ParametricEq.MIN_Q, ParametricEq.MAX_Q),
                        onValueChange = { pos -> onChange { it.copy(q = roundQ(fromLog(pos, ParametricEq.MIN_Q, ParametricEq.MAX_Q))) } },
                        enabled = active,
                        colors = sliderColors
                    )
                    Text(
                        appString(R.string.peq_q_hint, qToOctaves(band.q)),
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.textSecondary
                    )
                } else if (type.usesSlope) {
                    Text(
                        appString(R.string.peq_butterworth_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.textSecondary
                    )
                }

                // 声道
                Text(appString(R.string.peq_channel), style = MaterialTheme.typography.labelSmall, color = colorScheme.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    ParametricChannel.entries.forEach { ch ->
                        FilterChip(
                            selected = band.channelTarget == ch,
                            onClick = { onChange { it.copy(channel = ch.name) } },
                            enabled = enabled,
                            label = { Text(channelLabel(ch), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onDuplicate, enabled = enabled) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = appString(R.string.peq_duplicate), modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, enabled = enabled) {
                        Icon(Icons.Rounded.Delete, contentDescription = appString(R.string.peq_delete), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

/** Q 值对应的带宽（倍频程）。 */
private fun qToOctaves(q: Float): String {
    val x = 1.0 / (2.0 * q)
    val bw = 2.0 / ln(2.0) * kotlin.math.asinh(x)
    return String.format(Locale.US, "%.2f", bw)
}

@Composable
private fun ValueRow(
    label: String,
    value: String,
    enabled: Boolean,
    onClickValue: () -> Unit,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    val colorScheme = AsmrTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = colorScheme.textSecondary)
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onMinus, enabled = enabled) { Text("−") }
        Text(
            value,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .widthIn(min = 72.dp)
                .clickable(enabled = enabled, onClick = onClickValue)
                .padding(horizontal = 4.dp, vertical = 4.dp)
        )
        TextButton(onClick = onPlus, enabled = enabled) { Text("+") }
    }
}

/** 频响曲线：对数频率轴，显示总响应、每个频段的位置；点圆点可选中频段。 */
@Composable
private fun ParametricEqCurve(
    bands: List<ParametricEqBand>,
    preampDb: Float,
    selectedIndex: Int,
    onSelectBand: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = AsmrTheme.colorScheme
    val primary = colorScheme.primary
    val gridColor = colorScheme.textSecondary.copy(alpha = 0.18f)
    val zeroColor = colorScheme.textSecondary.copy(alpha = 0.45f)
    val rightColor = colorScheme.accent

    val steps = 160
    val freqs = remember { DoubleArray(steps + 1) { i -> CURVE_MIN_HZ * (CURVE_MAX_HZ / CURVE_MIN_HZ).pow(i / steps.toDouble()) } }
    val left = remember(bands, preampDb) {
        DoubleArray(freqs.size) { ParametricEq.responseDb(bands, preampDb, freqs[it], channel = ParametricChannel.Left) }
    }
    val hasChannelSpecific = bands.any { it.enabled && it.channelTarget != ParametricChannel.Both }
    val right = remember(bands, preampDb) {
        if (!hasChannelSpecific) null
        else DoubleArray(freqs.size) { ParametricEq.responseDb(bands, preampDb, freqs[it], channel = ParametricChannel.Right) }
    }
    val maxAbs = maxOf(left.maxOf { abs(it) }, right?.maxOf { abs(it) } ?: 0.0, 12.0)
    val range = (ceil(maxAbs / 6.0) * 6.0).coerceAtMost(48.0).toFloat()

    fun xOf(f: Double, w: Float): Float = (ln(f / CURVE_MIN_HZ) / ln(CURVE_MAX_HZ / CURVE_MIN_HZ)).toFloat() * w
    fun yOf(db: Double, h: Float): Float = (h / 2f - (db.toFloat().coerceIn(-range, range) / range) * (h / 2f))

    Box(modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(bands, preampDb) {
                    detectTapGestures { pos ->
                        val w = size.width.toFloat(); val h = size.height.toFloat()
                        var best = -1
                        var bestDist = Float.MAX_VALUE
                        bands.forEachIndexed { i, b ->
                            val f = b.frequencyHz.toDouble().coerceIn(CURVE_MIN_HZ, CURVE_MAX_HZ)
                            val y = yOf(ParametricEq.responseDb(bands, preampDb, f, channel = if (b.channelTarget == ParametricChannel.Right) ParametricChannel.Right else ParametricChannel.Left), h)
                            val d = (Offset(xOf(f, w), y) - pos).getDistance()
                            if (d < bestDist) { bestDist = d; best = i }
                        }
                        if (best >= 0 && bestDist < 48.dp.toPx()) onSelectBand(best)
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            // 网格
            listOf(50.0, 100.0, 200.0, 500.0, 1000.0, 2000.0, 5000.0, 10000.0).forEach { f ->
                val x = xOf(f, w)
                drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
            }
            var g = -range + 6f
            while (g < range) {
                val y = yOf(g.toDouble(), h)
                drawLine(if (abs(g) < 0.01f) zeroColor else gridColor, Offset(0f, y), Offset(w, y), strokeWidth = if (abs(g) < 0.01f) 1.5f else 1f)
                g += 6f
            }

            fun curvePath(values: DoubleArray): Path = Path().apply {
                values.forEachIndexed { i, v ->
                    val x = xOf(freqs[i], w); val y = yOf(v, h)
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
            }
            val leftPath = curvePath(left)
            val fill = Path().apply {
                addPath(leftPath)
                lineTo(w, yOf(0.0, h)); lineTo(0f, yOf(0.0, h)); close()
            }
            drawPath(fill, primary.copy(alpha = 0.14f))
            drawPath(leftPath, primary, style = Stroke(width = 2.5.dp.toPx()))
            if (right != null) {
                drawPath(
                    curvePath(right), rightColor,
                    style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)))
                )
            }

            bands.forEachIndexed { i, b ->
                val f = b.frequencyHz.toDouble().coerceIn(CURVE_MIN_HZ, CURVE_MAX_HZ)
                val ch = if (b.channelTarget == ParametricChannel.Right) ParametricChannel.Right else ParametricChannel.Left
                val y = yOf(ParametricEq.responseDb(bands, preampDb, f, channel = ch), h)
                val c = bandColor(i).copy(alpha = if (b.enabled) 1f else 0.35f)
                val r = if (i == selectedIndex) 7.dp.toPx() else 5.dp.toPx()
                drawCircle(c, radius = r, center = Offset(xOf(f, w), y))
                if (i == selectedIndex) {
                    drawCircle(Color.White, radius = r, center = Offset(xOf(f, w), y), style = Stroke(width = 2f))
                }
            }
        }
        // 刻度文字
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("20", "100", "1k", "10k", "20k").forEach {
                Text(it, style = MaterialTheme.typography.labelSmall, color = colorScheme.textSecondary.copy(alpha = 0.7f))
            }
        }
        Text(
            "±${range.roundToInt()} dB",
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.textSecondary.copy(alpha = 0.7f),
            modifier = Modifier.align(Alignment.TopStart).padding(2.dp)
        )
        if (right != null) {
            Text(
                appString(R.string.peq_curve_legend),
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.textSecondary.copy(alpha = 0.8f),
                modifier = Modifier.align(Alignment.TopEnd).padding(2.dp)
            )
        }
    }
}
