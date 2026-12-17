package com.harit.instatimer

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/** Home screen: total for today, list of tracked apps, 7-day chart and settings. */
class MainActivity : Activity() {

    private class Row(val pkg: String, val time: TextView, val sub: TextView, val bar: ProgressLine)

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var setupCard: LinearLayout
    private lateinit var ring: RingView
    private lateinit var opensVal: TextView
    private lateinit var streakVal: TextView
    private lateinit var avgVal: TextView
    private lateinit var appList: LinearLayout
    private lateinit var chart: BarChartView
    private val rows = mutableListOf<Row>()

    private val refresher = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Ui.BG
        window.navigationBarColor = Ui.BG
        Store.firstDay(this)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(32))
        }
        col.addView(tv(getString(R.string.app_name), 28f, bold = true))
        col.addView(tv("Time on your chosen apps today · resets at midnight", 13f, Ui.MUTED).apply {
            setPadding(0, dp(2), 0, dp(16))
        })

        setupCard = card()
        col.addView(setupCard, block())

        ring = RingView(this).apply { caption = "all apps today" }
        col.addView(ring, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(250)).apply {
            topMargin = dp(4); bottomMargin = dp(16)
        })

        val stats = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        opensVal = statBox(stats, "opens today")
        streakVal = statBox(stats, "days under limits")
        avgVal = statBox(stats, "7-day average")
        col.addView(stats, block())

        val appsHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        appsHeader.addView(header("Your apps"), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        appsHeader.addView(pill("+ Add apps", Ui.ACCENT, 14f).apply {
            setOnClickListener { startActivity(Intent(this@MainActivity, AppPickerActivity::class.java)) }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(40)))
        col.addView(appsHeader)

        appList = card().apply { setPadding(dp(8), dp(6), dp(8), dp(6)) }
        col.addView(appList, block())

        col.addView(header("Last 7 days · all apps"))
        val chartCard = card()
        chart = BarChartView(this)
        chartCard.addView(chart, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(190)))
        col.addView(chartCard, block())

        col.addView(header("Settings"))
        col.addView(buildSettings(), block())

        col.addView(tv(
            "Tap an app to change its daily limit or see its own chart. Keep this app allowed to run " +
                "in the background; the notification in your status bar means tracking is on.",
            12f, Ui.MUTED
        ).apply { setPadding(dp(4), dp(8), dp(4), 0) })

        setContentView(ScrollView(this).apply {
            setBackgroundColor(Ui.BG)
            isFillViewport = true
            addView(col)
        })
    }

    override fun onResume() {
        super.onResume()
        buildSetup()
        buildAppList()
        TrackerService.start(this)
        handler.post(refresher)
    }

    override fun onPause() {
        handler.removeCallbacks(refresher)
        super.onPause()
    }

    private fun refresh() {
        ring.ms = Store.totalMs(this)
        ring.limitMin = Store.totalLimitMin(this)
        ring.invalidate()
        opensVal.text = Store.totalOpens(this).toString()
        streakVal.text = Store.streak(this).toString()
        avgVal.text = Fmt.short(Store.weekAvgMs(this, null))

        rows.forEach { r ->
            val ms = Store.timeMs(this, r.pkg)
            val lim = Store.limitMin(this, r.pkg)
            val opens = Store.opens(this, r.pkg)
            r.time.text = Fmt.short(ms)
            r.time.setTextColor(Fmt.color(ms, lim))
            r.sub.text = "$opens ${if (opens == 1) "open" else "opens"} · limit ${lim}m"
            r.bar.ms = ms
            r.bar.limitMin = lim
            r.bar.invalidate()
        }

        chart.setWeek(Store.totalLimitMin(this)) { Store.totalMs(this, it) }
    }

    // ---------- Tracked app list ----------

    private fun buildAppList() {
        appList.removeAllViews()
        rows.clear()
        val apps = Store.tracked(this).sortedByDescending { Store.timeMs(this, it) }
        if (apps.isEmpty()) {
            appList.addView(tv("No apps yet. Tap \"+ Add apps\" to choose which apps to track.", 14f, Ui.MUTED).apply {
                setPadding(dp(8), dp(14), dp(8), dp(14))
            })
            return
        }
        apps.forEach { pkg ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(10), dp(8), dp(10))
                isClickable = true
                setOnClickListener {
                    startActivity(Intent(this@MainActivity, AppDetailActivity::class.java)
                        .putExtra(AppDetailActivity.EXTRA_PKG, pkg))
                }
            }
            row.addView(ImageView(this).apply { setImageDrawable(Apps.icon(this@MainActivity, pkg)) },
                LinearLayout.LayoutParams(dp(40), dp(40)).apply { rightMargin = dp(12) })

            val middle = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            middle.addView(tv(Apps.label(this, pkg), 15f, bold = true))
            val sub = tv("", 12f, Ui.MUTED)
            middle.addView(sub)
            val bar = ProgressLine(this)
            middle.addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(6)).apply {
                topMargin = dp(6)
            })
            row.addView(middle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

            val time = tv("0m", 17f, bold = true).apply { gravity = Gravity.END }
            row.addView(time, LinearLayout.LayoutParams(dp(76), LinearLayout.LayoutParams.WRAP_CONTENT))

            appList.addView(row)
            rows += Row(pkg, time, sub, bar)
        }
    }

    // ---------- Setup (permissions) ----------

    private class Step(val title: String, val desc: String, val action: () -> Unit)

    private fun buildSetup() {
        setupCard.removeAllViews()
        val missing = mutableListOf<Step>()
        if (!Perms.usage(this)) missing += Step(
            "Usage access",
            "Needed to see which app is open. Find ${getString(R.string.app_name)} in the list and turn it on."
        ) { openSettings(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        if (!Perms.overlay(this)) missing += Step(
            "Display over other apps",
            "Needed for the floating timer and the pause screen."
        ) { openSettings(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) }
        if (!Perms.notifications(this)) missing += Step(
            "Notifications",
            "For the live total and limit warnings."
        ) { if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1) }
        if (!Perms.battery(this)) missing += Step(
            "Run in background",
            "Stops Android from closing the tracker to save battery."
        ) { requestBattery() }

        if (missing.isEmpty()) {
            setupCard.visibility = View.GONE
            return
        }
        setupCard.visibility = View.VISIBLE
        setupCard.addView(tv("Finish setup (${missing.size} left)", 17f, bold = true))
        missing.forEach { step ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(12), 0, 0)
            }
            val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            texts.addView(tv(step.title, 15f, bold = true))
            texts.addView(tv(step.desc, 12f, Ui.MUTED))
            row.addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(pill("Allow", Ui.ACCENT, 14f).apply { setOnClickListener { step.action() } },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(40)).apply { leftMargin = dp(12) })
            setupCard.addView(row)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        buildSetup()
    }

    @SuppressLint("BatteryLife")
    private fun requestBattery() {
        try {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        } catch (_: Exception) {
            openSettings(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    private fun openSettings(i: Intent) {
        try {
            startActivity(i)
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
    }

    // ---------- Settings ----------

    private fun buildSettings(): LinearLayout {
        val c = card()
        c.addView(toggle("Floating timer over tracked apps", Store.bubbleOn(this)) { Store.setBubbleOn(this, it) })
        c.addView(tv("Drag the timer anywhere; it remembers the spot.", 12f, Ui.MUTED))
        c.addView(toggle("Pause screen before opening", Store.pauseOn(this)) { Store.setPauseOn(this, it) })
        c.addView(tv("Waits 5 seconds and asks if you really want to open the app.", 12f, Ui.MUTED))
        return c
    }

    @Suppress("DEPRECATION")
    private fun toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) = Switch(this).apply {
        text = label
        textSize = 15f
        setTextColor(android.graphics.Color.WHITE)
        isChecked = on
        setPadding(0, dp(12), 0, dp(2))
        setOnCheckedChangeListener { _, checked -> onChange(checked) }
    }
}
