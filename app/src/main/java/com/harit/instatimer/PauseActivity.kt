package com.harit.instatimer

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout

/** "Still want to open <app>?" screen shown when a new session of a tracked app starts. */
class PauseActivity : Activity() {

    companion object {
        const val EXTRA_PKG = "pkg"
        @Volatile var visible = false
        private const val WAIT_SECONDS = 5
    }

    private val handler = Handler(Looper.getMainLooper())
    private var secondsLeft = WAIT_SECONDS
    private var openBtn: Button? = null
    private var animator: ObjectAnimator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Ui.BG
        window.navigationBarColor = Ui.BG
        render()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        render()
    }

    private fun render() {
        handler.removeCallbacks(countdown)
        animator?.cancel()
        secondsLeft = WAIT_SECONDS

        val pkg = intent.getStringExtra(EXTRA_PKG) ?: run { finish(); return }
        val name = Apps.label(this, pkg)
        val ms = Store.timeMs(this, pkg)
        val limit = Store.limitMin(this, pkg)
        val opens = Store.opens(this, pkg)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Ui.BG)
            setPadding(dp(28), dp(48), dp(28), dp(48))
        }

        // Breathing circle with the app's icon in the middle.
        val frame = FrameLayout(this)
        val circle = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Fmt.color(ms, limit))
                alpha = 70
            }
        }
        frame.addView(circle, FrameLayout.LayoutParams(dp(130), dp(130), Gravity.CENTER))
        frame.addView(ImageView(this).apply { setImageDrawable(Apps.icon(this@PauseActivity, pkg)) },
            FrameLayout.LayoutParams(dp(52), dp(52), Gravity.CENTER))
        root.addView(frame, LinearLayout.LayoutParams(dp(150), dp(150)).apply { bottomMargin = dp(20) })
        animator = ObjectAnimator.ofPropertyValuesHolder(
            circle,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 0.7f, 1.15f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.7f, 1.15f)
        ).apply {
            duration = 4000
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            start()
        }

        root.addView(centered(tv("Breathe in… breathe out.", 14f, Ui.MUTED)))
        root.addView(centered(tv("Still want to open $name?", 26f, bold = true)).apply {
            setPadding(0, dp(10), 0, dp(16))
        })
        val over = ms - limit * 60_000L
        val status = if (over > 0) "You're ${Fmt.short(over)} over your ${limit}m limit today."
        else "${Fmt.short(ms)} used of your ${limit}m today."
        root.addView(centered(tv(status, 16f, Fmt.color(ms, limit), bold = true)))
        root.addView(centered(tv("This is open #$opens today.", 15f, 0xFFB8BDC9.toInt())).apply {
            setPadding(0, dp(4), 0, dp(36))
        })

        root.addView(pill("Not now", Fmt.GREEN, 16f).apply { setOnClickListener { goHome() } },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(54)))
        val ob = pill("", 0xFF262B36.toInt(), 16f).apply { setOnClickListener { finish() } }
        openBtn = ob
        root.addView(ob, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(54)).apply {
            topMargin = dp(12)
        })
        updateOpenBtn()
        setContentView(root)
        handler.postDelayed(countdown, 1000)
    }

    private fun centered(v: android.widget.TextView) = v.apply { gravity = Gravity.CENTER }

    private val countdown = object : Runnable {
        override fun run() {
            secondsLeft--
            updateOpenBtn()
            if (secondsLeft > 0) handler.postDelayed(this, 1000)
        }
    }

    private fun updateOpenBtn() {
        val b = openBtn ?: return
        if (secondsLeft > 0) {
            b.text = "Open anyway ($secondsLeft)"
            b.alpha = 0.45f
            b.isEnabled = false
        } else {
            b.text = "Open anyway"
            b.alpha = 1f
            b.isEnabled = true
        }
    }

    private fun goHome() {
        startActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        finish()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        goHome()
    }

    override fun onResume() {
        super.onResume()
        visible = true
    }

    override fun onPause() {
        visible = false
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacks(countdown)
        animator?.cancel()
        super.onDestroy()
    }
}
