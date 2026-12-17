package com.harit.instatimer

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView

/** The small draggable timer pill that floats over Instagram. */
class OverlayBubble(private val ctx: Context) {
    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = ctx.resources.displayMetrics.density
    private var view: TextView? = null
    private var params: WindowManager.LayoutParams? = null
    private val bg = GradientDrawable().apply { cornerRadius = 22 * density }

    private var downX = 0f
    private var downY = 0f
    private var startX = 0
    private var startY = 0

    fun show(ms: Long, limitMin: Int) {
        if (view == null) create()
        val v = view ?: return
        val over = ms - limitMin * 60_000L
        v.text = if (over > 0) "${Fmt.clock(ms)}  +${Fmt.short(over)}" else Fmt.clock(ms)
        bg.setColor(Fmt.color(ms, limitMin))
    }

    fun hide() {
        val v = view ?: return
        try {
            wm.removeView(v)
        } catch (_: Exception) {
        }
        view = null
        params = null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun create() {
        val pad = (14 * density).toInt()
        val padV = (7 * density).toInt()
        val tv = TextView(ctx).apply {
            setTextColor(Color.WHITE)
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            fontFeatureSettings = "tnum"
            setPadding(pad, padV, pad, padV)
            background = bg
            elevation = 6 * density
            alpha = 0.95f
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = Store.bubbleX(ctx)
            y = Store.bubbleY(ctx)
        }
        tv.setOnTouchListener { v, ev ->
            val p = params ?: return@setOnTouchListener false
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX; downY = ev.rawY; startX = p.x; startY = p.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    p.x = (startX + (ev.rawX - downX)).toInt().coerceAtLeast(0)
                    p.y = (startY + (ev.rawY - downY)).toInt().coerceAtLeast(0)
                    try { wm.updateViewLayout(v, p) } catch (_: Exception) {}
                    true
                }
                MotionEvent.ACTION_UP -> {
                    Store.setBubblePos(ctx, p.x, p.y)
                    true
                }
                else -> false
            }
        }
        try {
            wm.addView(tv, lp)
            view = tv
            params = lp
        } catch (_: Exception) {
        }
    }
}
