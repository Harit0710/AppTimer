package com.harit.instatimer

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import java.time.LocalDate
import kotlin.math.min

/**
 * All saved data. Time and opens are stored per app per calendar day
 * (keys like t_com.instagram.android_2026-12-18), so every day starts from zero at midnight.
 */
object Store {
    private const val DEFAULT_LIMIT = 30
    private val DEFAULT_APPS = listOf("com.instagram.android")

    private fun p(c: Context): SharedPreferences =
        c.getSharedPreferences("insta_timer", Context.MODE_PRIVATE)

    fun today(): LocalDate = LocalDate.now()

    // ----- Which apps are tracked -----

    fun tracked(c: Context): Set<String> {
        val s = p(c).getStringSet("tracked", null)
        if (s != null) return HashSet(s)
        val installed = DEFAULT_APPS.filter { Apps.isInstalled(c, it) }.toSet()
        p(c).edit().putStringSet("tracked", installed).apply()
        return installed
    }

    fun setTracked(c: Context, pkg: String, on: Boolean) {
        val s = tracked(c).toMutableSet()
        if (on) s.add(pkg) else s.remove(pkg)
        p(c).edit().putStringSet("tracked", s).apply()
    }

    // ----- Per-app numbers -----

    fun timeMs(c: Context, pkg: String, d: LocalDate = today()): Long = p(c).getLong("t_${pkg}_$d", 0L)
    fun addTime(c: Context, pkg: String, ms: Long) {
        if (ms <= 0) return
        val d = today()
        p(c).edit().putLong("t_${pkg}_$d", timeMs(c, pkg, d) + ms).apply()
    }

    fun opens(c: Context, pkg: String, d: LocalDate = today()): Int = p(c).getInt("o_${pkg}_$d", 0)
    fun addOpen(c: Context, pkg: String) {
        val d = today()
        p(c).edit().putInt("o_${pkg}_$d", opens(c, pkg, d) + 1).apply()
    }

    fun limitMin(c: Context, pkg: String): Int = p(c).getInt("lim_$pkg", DEFAULT_LIMIT)
    fun setLimitMin(c: Context, pkg: String, v: Int) = p(c).edit().putInt("lim_$pkg", v).apply()

    fun notified(c: Context, kind: String, pkg: String): Boolean =
        p(c).getBoolean("n_${kind}_${pkg}_${today()}", false)
    fun setNotified(c: Context, kind: String, pkg: String) =
        p(c).edit().putBoolean("n_${kind}_${pkg}_${today()}", true).apply()

    // ----- Totals across all tracked apps -----

    fun totalMs(c: Context, d: LocalDate = today()): Long = tracked(c).sumOf { timeMs(c, it, d) }
    fun totalOpens(c: Context, d: LocalDate = today()): Int = tracked(c).sumOf { opens(c, it, d) }
    fun totalLimitMin(c: Context): Int = maxOf(5, tracked(c).sumOf { limitMin(c, it) })

    // ----- Settings -----

    fun bubbleOn(c: Context): Boolean = p(c).getBoolean("bubble", true)
    fun setBubbleOn(c: Context, v: Boolean) = p(c).edit().putBoolean("bubble", v).apply()

    fun pauseOn(c: Context): Boolean = p(c).getBoolean("pause", true)
    fun setPauseOn(c: Context, v: Boolean) = p(c).edit().putBoolean("pause", v).apply()

    fun bubbleX(c: Context): Int = p(c).getInt("bx", 40)
    fun bubbleY(c: Context): Int = p(c).getInt("by", 260)
    fun setBubblePos(c: Context, x: Int, y: Int) = p(c).edit().putInt("bx", x).putInt("by", y).apply()

    /** First day the app was used, so streaks and averages ignore days before install. */
    fun firstDay(c: Context): LocalDate {
        val s = p(c).getString("first", null)
        if (s == null) {
            val t = today()
            p(c).edit().putString("first", t.toString()).apply()
            return t
        }
        return LocalDate.parse(s)
    }

    /** Consecutive days (including today so far) where every tracked app stayed under its limit. */
    fun streak(c: Context): Int {
        val apps = tracked(c)
        val first = firstDay(c)
        var d = today()
        var n = 0
        while (!d.isBefore(first) && apps.all { timeMs(c, it, d) <= limitMin(c, it) * 60_000L }) {
            n++
            d = d.minusDays(1)
        }
        return n
    }

    /** Average per day over the last 7 tracked days; pkg = null means all tracked apps together. */
    fun weekAvgMs(c: Context, pkg: String?): Long {
        val first = firstDay(c)
        var d = today()
        var total = 0L
        var days = 0
        repeat(7) {
            if (!d.isBefore(first)) {
                total += if (pkg == null) totalMs(c, d) else timeMs(c, pkg, d)
                days++
            }
            d = d.minusDays(1)
        }
        return if (days == 0) 0 else total / days
    }
}

/** Looks up installed apps, their names and icons. */
object Apps {
    data class AppInfo(val pkg: String, val label: String)

    private val labelCache = HashMap<String, String>()

    fun isInstalled(c: Context, pkg: String): Boolean = try {
        c.packageManager.getApplicationInfo(pkg, 0); true
    } catch (_: Exception) {
        false
    }

    fun label(c: Context, pkg: String): String = labelCache.getOrPut(pkg) {
        try {
            val pm = c.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (_: Exception) {
            pkg
        }
    }

    fun icon(c: Context, pkg: String): Drawable? = try {
        c.packageManager.getApplicationIcon(pkg)
    } catch (_: Exception) {
        null
    }

    /** Every app that has an icon in the app drawer, except InstaTimer itself. */
    @Suppress("DEPRECATION")
    fun launchable(c: Context): List<AppInfo> {
        val pm = c.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(i, 0)
            .map { AppInfo(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .distinctBy { it.pkg }
            .filter { it.pkg != c.packageName }
            .sortedBy { it.label.lowercase() }
    }
}

object Fmt {
    const val GREEN = 0xFF2E9E5B.toInt()
    const val AMBER = 0xFFF0A020.toInt()
    const val RED = 0xFFE0413A.toInt()

    /** 07:42 or 1:02:09 */
    fun clock(ms: Long): String {
        val s = ms / 1000
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) String.format("%d:%02d:%02d", h, m, sec)
        else String.format("%02d:%02d", m, sec)
    }

    /** 42m or 1h 05m */
    fun short(ms: Long): String {
        val m = ms / 60_000
        return if (m >= 60) String.format("%dh %02dm", m / 60, m % 60) else "${m}m"
    }

    fun fraction(ms: Long, limitMin: Int): Float = ms / (maxOf(1, limitMin) * 60_000f)

    fun color(ms: Long, limitMin: Int): Int {
        val f = fraction(ms, limitMin)
        return when {
            f >= 1f -> RED
            f >= 0.7f -> AMBER
            else -> GREEN
        }
    }
}

object Draw {
    /** Progress ring used by the screens and the home screen widget. */
    fun ring(cv: Canvas, w: Float, h: Float, ms: Long, limitMin: Int) {
        val size = min(w, h)
        val sw = size * 0.08f
        val r = size / 2f - sw
        val cx = w / 2f
        val cy = h / 2f
        val oval = RectF(cx - r, cy - r, cx + r, cy + r)
        val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = sw; color = 0xFF262B36.toInt()
        }
        cv.drawArc(oval, 0f, 360f, false, track)
        val f = Fmt.fraction(ms, limitMin).coerceIn(0f, 1f)
        if (f > 0f) {
            val prog = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = sw
                strokeCap = Paint.Cap.ROUND; color = Fmt.color(ms, limitMin)
            }
            cv.drawArc(oval, -90f, 360f * f, false, prog)
        }
    }
}

object Perms {
    fun usage(c: Context): Boolean {
        val ops = c.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
        }
        return if (mode == AppOpsManager.MODE_DEFAULT) {
            c.checkCallingOrSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
        } else mode == AppOpsManager.MODE_ALLOWED
    }

    fun overlay(c: Context): Boolean = Settings.canDrawOverlays(c)

    fun notifications(c: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun battery(c: Context): Boolean =
        (c.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(c.packageName)
}
