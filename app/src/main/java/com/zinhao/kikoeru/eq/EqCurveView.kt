package com.zinhao.kikoeru.eq

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import kotlin.math.ln
import kotlin.math.pow

/** 画出当前均衡曲线（对数频率轴），只是示意，方便看出整体是提了高频还是低频。 */
class EqCurveView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null,
) : View(context, attrs) {

    var accentColor: Int = Color.parseColor("#E2B4BD")
        set(value) { field = value; invalidate() }

    private var bands: List<EqBand> = emptyList()
    private var preamp = 0f

    private fun dp(v: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(60, 255, 255, 255); strokeWidth = dp(1f)
    }
    private val zeroPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(120, 255, 255, 255); strokeWidth = dp(1f)
    }
    private val curvePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = dp(2.5f); strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(170, 255, 255, 255); textSize = dp(10f)
    }

    fun setPreset(preset: EqPreset) {
        bands = preset.bands.sortedBy { it.freq }
        preamp = preset.preampDb
        invalidate()
    }

    private val logMin = ln(EqPreset.MIN_FREQ)
    private val logMax = ln(EqPreset.MAX_FREQ)
    private fun xOf(f: Float, w: Float) = ((ln(f) - logMin) / (logMax - logMin)) * w
    private fun yOf(g: Float, top: Float, h: Float): Float {
        val range = EqPreset.MAX_GAIN
        return top + h / 2f - (g.coerceIn(-range, range) / range) * (h / 2f)
    }

    /** 在对数频率上对相邻频段做平滑插值。 */
    private fun gainAt(f: Float): Float {
        if (bands.isEmpty()) return 0f
        if (f <= bands.first().freq) return bands.first().gain
        if (f >= bands.last().freq) return bands.last().gain
        for (i in 0 until bands.lastIndex) {
            val a = bands[i]; val b = bands[i + 1]
            if (f in a.freq..b.freq) {
                val t = (ln(f) - ln(a.freq)) / (ln(b.freq) - ln(a.freq))
                val s = t * t * (3 - 2 * t) // smoothstep
                return a.gain + (b.gain - a.gain) * s
            }
        }
        return 0f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val top = dp(4f)
        val h = height - dp(18f) - top

        for (f in floatArrayOf(50f, 100f, 200f, 500f, 1000f, 2000f, 5000f, 10000f)) {
            val x = xOf(f, w)
            canvas.drawLine(x, top, x, top + h, gridPaint)
            canvas.drawText(EqPreset.formatFreq(f), x + dp(2f), height - dp(4f), textPaint)
        }
        for (g in floatArrayOf(-10f, -5f, 5f, 10f)) {
            val y = yOf(g, top, h)
            canvas.drawLine(0f, y, w, y, gridPaint)
        }
        canvas.drawLine(0f, yOf(0f, top, h), w, yOf(0f, top, h), zeroPaint)

        val path = Path()
        val steps = 120
        for (i in 0..steps) {
            val f = EqPreset.MIN_FREQ * (EqPreset.MAX_FREQ / EqPreset.MIN_FREQ).pow(i / steps.toFloat())
            val x = xOf(f, w)
            val y = yOf(gainAt(f) + preamp, top, h)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        val fill = Path(path).apply {
            lineTo(w, yOf(0f, top, h)); lineTo(0f, yOf(0f, top, h)); close()
        }
        fillPaint.color = Color.argb(60, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
        canvas.drawPath(fill, fillPaint)
        curvePaint.color = accentColor
        canvas.drawPath(path, curvePaint)

        dotPaint.color = accentColor
        for (b in bands) {
            canvas.drawCircle(xOf(b.freq, w), yOf(b.gain + preamp, top, h), dp(3.5f), dotPaint)
        }
    }
}
