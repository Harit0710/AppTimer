package com.harit.instatimer

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/** Big ring with the live timer in the middle. */
class RingView(c: Context) : View(c) {
    var ms = 0L
    var limitMin = 30
    var caption = "today"

    private val big = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt(); textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD; fontFeatureSettings = "tnum"
    }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        Draw.ring(canvas, w, h, ms, limitMin)
        val size = min(w, h)
        big.textSize = size * 0.16f
        small.textSize = size * 0.062f
        val base = h / 2f + big.textSize * 0.2f
        canvas.drawText(Fmt.clock(ms), w / 2f, base, big)

        val over = ms - limitMin * 60_000L
        small.color = if (over > 0) Fmt.RED else Ui.MUTED
        val sub = if (over > 0) "${Fmt.short(over)} over the ${limitMin}m limit" else "of ${limitMin}m daily limit"
        canvas.drawText(sub, w / 2f, base + small.textSize * 1.9f, small)
        small.color = Ui.MUTED
        canvas.drawText(caption, w / 2f, h / 2f - big.textSize * 0.95f, small)
    }
}

/** Thin progress bar used in the app list. */
class ProgressLine(c: Context) : View(c) {
    var ms = 0L
    var limitMin = 30
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF262B36.toInt() }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        val r = h / 2f
        canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), h), r, r, track)
        val f = Fmt.fraction(ms, limitMin).coerceIn(0f, 1f)
        if (f > 0f) {
            fill.color = Fmt.color(ms, limitMin)
            canvas.drawRoundRect(RectF(0f, 0f, max(h, width * f), h), r, r, fill)
        }
    }
}

/** Seven-day bar chart with a dashed line at the daily limit. */
class BarChartView(c: Context) : View(c) {
    var values: List<Long> = emptyList()
    var labels: List<String> = emptyList()
    var limitMin = 30

    private val d = resources.displayMetrics.density
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Ui.MUTED; textAlign = Paint.Align.CENTER; textSize = 11 * d
    }
    private val valueText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE6E8EE.toInt(); textAlign = Paint.Align.CENTER; textSize = 11 * d
        typeface = Typeface.DEFAULT_BOLD
    }
    private val limitLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF6B7280.toInt(); style = Paint.Style.STROKE; strokeWidth = 1.5f * d
        pathEffect = DashPathEffect(floatArrayOf(8 * d, 6 * d), 0f)
    }

    /** Fills the chart with the last 7 days using the given lookup. */
    fun setWeek(limit: Int, valueFor: (LocalDate) -> Long) {
        val today = Store.today()
        val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
        values = days.map(valueFor)
        labels = days.map {
            if (it == today) "Today" else it.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
        }
        limitMin = limit
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (values.isEmpty()) return
        val top = 22 * d
        val bottom = height - 24 * d
        val chartH = bottom - top
        val limitMs = limitMin * 60_000L
        val maxV = max(values.maxOrNull() ?: 0L, limitMs) * 1.1f
        val slot = width.toFloat() / values.size
        val barW = slot * 0.55f

        values.forEachIndexed { i, v ->
            val cx = slot * i + slot / 2f
            val bh = max(if (v > 0) 4 * d else 0f, chartH * (v / maxV))
            barPaint.color = Fmt.color(v, limitMin)
            barPaint.alpha = if (i == values.lastIndex) 255 else 150
            canvas.drawRoundRect(RectF(cx - barW / 2, bottom - bh, cx + barW / 2, bottom), 6 * d, 6 * d, barPaint)
            if (v >= 60_000L) canvas.drawText(Fmt.short(v), cx, bottom - bh - 6 * d, valueText)
            canvas.drawText(labels.getOrElse(i) { "" }, cx, height - 6 * d, text)
        }

        val ly = bottom - chartH * (limitMs / maxV)
        canvas.drawLine(0f, ly, width.toFloat(), ly, limitLine)
    }
}
