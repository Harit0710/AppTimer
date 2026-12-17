package com.harit.instatimer

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Colours and small builders shared by all screens (the UI is built in code, no XML layouts). */
object Ui {
    const val BG = 0xFF0F1115.toInt()
    const val CARD = 0xFF181C24.toInt()
    const val MUTED = 0xFF9AA0AE.toInt()
    const val ACCENT = 0xFFC13584.toInt()
}

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

fun Context.tv(s: String, size: Float, color: Int = Color.WHITE, bold: Boolean = false): TextView =
    TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

fun Context.card(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(16), dp(16), dp(16), dp(16))
    background = GradientDrawable().apply { cornerRadius = dp(18).toFloat(); setColor(Ui.CARD) }
}

fun Context.pill(s: String, color: Int, textSizeSp: Float = 15f): Button = Button(this).apply {
    text = s
    isAllCaps = false
    textSize = textSizeSp
    setTextColor(Color.WHITE)
    minWidth = 0
    minimumWidth = 0
    minHeight = 0
    minimumHeight = 0
    setPadding(dp(18), 0, dp(18), 0)
    background = GradientDrawable().apply { cornerRadius = dp(24).toFloat(); setColor(color) }
    stateListAnimator = null
}

fun Context.header(s: String): TextView = tv(s, 16f, bold = true).apply {
    setPadding(dp(4), dp(10), 0, dp(10))
}

fun Context.block(bottomDp: Int = 14): LinearLayout.LayoutParams = LinearLayout.LayoutParams(
    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
).apply { bottomMargin = dp(bottomDp) }

/** Adds a stat tile (big number + small caption) to a horizontal row; returns the number view. */
fun Context.statBox(parent: LinearLayout, caption: String): TextView {
    val box = card().apply {
        gravity = android.view.Gravity.CENTER_HORIZONTAL
        setPadding(dp(8), dp(14), dp(8), dp(14))
    }
    val v = tv("0", 22f, bold = true).apply { gravity = android.view.Gravity.CENTER }
    box.addView(v)
    box.addView(tv(caption, 12f, Ui.MUTED).apply { gravity = android.view.Gravity.CENTER })
    val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
        if (parent.childCount > 0) leftMargin = dp(10)
    }
    parent.addView(box, lp)
    return v
}
