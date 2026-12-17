package com.harit.instatimer

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

/** One app's page: live ring, its own stats and chart, its daily limit, and "stop tracking". */
class AppDetailActivity : Activity() {

    companion object {
        const val EXTRA_PKG = "pkg"
        private const val MIN_LIMIT = 5
        private const val MAX_LIMIT = 240
        private const val STEP = 5
    }

    private lateinit var pkg: String
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var ring: RingView
    private lateinit var opensVal: TextView
    private lateinit var avgVal: TextView
    private lateinit var limitVal: TextView
    private lateinit var limitLabel: TextView
    private lateinit var chart: BarChartView

    private val refresher = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pkg = intent.getStringExtra(EXTRA_PKG) ?: run { finish(); return }
        window.statusBarColor = Ui.BG
        window.navigationBarColor = Ui.BG

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(32))
        }

        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(ImageView(this).apply { setImageDrawable(Apps.icon(this@AppDetailActivity, pkg)) },
            LinearLayout.LayoutParams(dp(44), dp(44)).apply { rightMargin = dp(14) })
        head.addView(tv(Apps.label(this, pkg), 26f, bold = true))
        col.addView(head, block(16))

        ring = RingView(this)
        col.addView(ring, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(240)).apply {
            bottomMargin = dp(16)
        })

        val stats = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        opensVal = statBox(stats, "opens today")
        avgVal = statBox(stats, "7-day average")
        limitVal = statBox(stats, "daily limit")
        col.addView(stats, block())

        col.addView(header("Last 7 days"))
        val chartCard = card()
        chart = BarChartView(this)
        chartCard.addView(chart, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(190)))
        col.addView(chartCard, block())

        col.addView(header("Daily limit"))
        val limitCard = card()
        limitLabel = tv("", 15f, bold = true)
        limitCard.addView(limitLabel)
        val seek = SeekBar(this).apply {
            max = (MAX_LIMIT - MIN_LIMIT) / STEP
            progress = ((Store.limitMin(this@AppDetailActivity, pkg) - MIN_LIMIT) / STEP).coerceIn(0, max)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) Store.setLimitMin(this@AppDetailActivity, pkg, MIN_LIMIT + p * STEP)
                    refresh()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) = UsageWidget.updateAll(this@AppDetailActivity)
            })
        }
        limitCard.addView(seek, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44)))
        limitCard.addView(tv("The timer turns amber at 70% of this and red once you pass it.", 12f, Ui.MUTED))
        col.addView(limitCard, block())

        col.addView(pill("Stop tracking this app", Fmt.RED, 15f).apply {
            setOnClickListener {
                Store.setTracked(this@AppDetailActivity, pkg, false)
                UsageWidget.updateAll(this@AppDetailActivity)
                finish()
            }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(50)).apply { topMargin = dp(6) })
        col.addView(tv("Its past data is kept, so adding it back later restores its history.", 12f, Ui.MUTED).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, 0)
        })

        setContentView(ScrollView(this).apply {
            setBackgroundColor(Ui.BG)
            addView(col)
        })
    }

    override fun onResume() {
        super.onResume()
        handler.post(refresher)
    }

    override fun onPause() {
        handler.removeCallbacks(refresher)
        super.onPause()
    }

    private fun refresh() {
        val ms = Store.timeMs(this, pkg)
        val lim = Store.limitMin(this, pkg)
        ring.ms = ms
        ring.limitMin = lim
        ring.invalidate()
        opensVal.text = Store.opens(this, pkg).toString()
        avgVal.text = Fmt.short(Store.weekAvgMs(this, pkg))
        limitVal.text = "${lim}m"
        limitLabel.text = "${lim} minutes a day"
        chart.setWeek(lim) { Store.timeMs(this, pkg, it) }
    }
}
