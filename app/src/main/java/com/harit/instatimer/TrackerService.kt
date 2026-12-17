package com.harit.instatimer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock

/**
 * Runs in the background and checks every second which app is on screen. While one of the
 * tracked apps is in front, its time for today goes up. Leaving the app pauses its timer;
 * coming back resumes from the same total. Each day is stored separately, so totals reset at midnight.
 */
class TrackerService : Service() {

    companion object {
        private const val CH_TRACK = "tracker"
        private const val CH_ALERT = "alerts"
        private const val NOTIF_ID = 1

        /** Leaving an app for less than this and coming back counts as the same "open". */
        private const val SESSION_GAP_MS = 15_000L

        // UsageEvents.Event.ACTIVITY_RESUMED / ACTIVITY_PAUSED (same values as the older
        // MOVE_TO_FOREGROUND / MOVE_TO_BACKGROUND on Android 8–9).
        private const val EV_RESUMED = 1
        private const val EV_PAUSED = 2

        @Volatile var pauseLaunchedAt = 0L
        @Volatile var pausePkg: String? = null

        fun start(c: Context) {
            if (!Perms.usage(c)) return
            try {
                c.startForegroundService(Intent(c, TrackerService::class.java))
            } catch (_: Exception) {
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var usm: UsageStatsManager
    private lateinit var pm: PowerManager
    private lateinit var nm: NotificationManager
    private var bubble: OverlayBubble? = null

    private var running = false
    private var firstRead = true
    private var processedTs = 0L
    private var fgPkg: String? = null

    private var lastTick = 0L
    private var sessionPkg: String? = null
    private val lastSeen = HashMap<String, Long>()
    private var lastNotifText = ""

    private val tick = object : Runnable {
        override fun run() {
            try {
                step()
            } catch (_: Exception) {
            }
            handler.postDelayed(this, if (pm.isInteractive) 1000L else 5000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = buildNotif(summaryText())
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
        if (!running) {
            running = true
            Store.firstDay(this)
            lastTick = SystemClock.elapsedRealtime()
            bubble = OverlayBubble(this)
            handler.post(tick)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        bubble?.hide()
        running = false
        super.onDestroy()
    }

    private fun step() {
        val nowWall = System.currentTimeMillis()
        val nowEl = SystemClock.elapsedRealtime()
        // Cap each step so a long gap (phone in deep sleep) never adds a big jump.
        val delta = (nowEl - lastTick).coerceIn(0L, 6000L)
        lastTick = nowEl

        readEvents(nowWall)

        val fg = fgPkg
        val tracked = Store.tracked(this)
        val active: String? = if (pm.isInteractive && fg != null && tracked.contains(fg)) fg else null
        val pauseShowing = PauseActivity.visible || nowEl - pauseLaunchedAt < 3000L

        if (active != null) {
            if (sessionPkg != active) {
                sessionPkg = active
                val last = lastSeen[active] ?: 0L
                if (last == 0L || nowEl - last > SESSION_GAP_MS) {
                    Store.addOpen(this, active)
                    if (Store.pauseOn(this) && Perms.overlay(this)) launchPause(active, nowEl)
                }
            }
            lastSeen[active] = nowEl
            Store.addTime(this, active, delta)
        } else {
            sessionPkg = null
            // While the pause screen is up, keep that app's session alive so tapping
            // "Open anyway" doesn't count as a second open.
            val pp = pausePkg
            if (pauseShowing && pp != null) lastSeen[pp] = nowEl
        }

        if (active != null && !pauseShowing && Store.bubbleOn(this) && Perms.overlay(this)) {
            bubble?.show(Store.timeMs(this, active), Store.limitMin(this, active))
        } else {
            bubble?.hide()
        }

        if (active != null) checkAlerts(active)

        val text = summaryText()
        if (text != lastNotifText) {
            lastNotifText = text
            nm.notify(NOTIF_ID, buildNotif(text))
            UsageWidget.updateAll(this)
        }
    }

    /** Works out which app is in the foreground from the system's app-usage events. */
    private fun readEvents(now: Long) {
        val begin = if (firstRead) now - 10 * 60_000L else maxOf(processedTs - 1000L, now - 10_000L)
        firstRead = false
        val events = usm.queryEvents(begin, now) ?: return
        val e = UsageEvents.Event()
        var maxTs = processedTs
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.timeStamp <= processedTs) continue
            when (e.eventType) {
                EV_RESUMED -> fgPkg = e.packageName
                EV_PAUSED -> if (e.packageName == fgPkg) fgPkg = null
            }
            if (e.timeStamp > maxTs) maxTs = e.timeStamp
        }
        processedTs = maxTs
    }

    private fun launchPause(pkg: String, nowEl: Long) {
        pauseLaunchedAt = nowEl
        pausePkg = pkg
        val i = Intent(this, PauseActivity::class.java)
            .putExtra(PauseActivity.EXTRA_PKG, pkg)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        try {
            startActivity(i)
        } catch (_: Exception) {
        }
    }

    private fun checkAlerts(pkg: String) {
        val ms = Store.timeMs(this, pkg)
        val limit = Store.limitMin(this, pkg)
        val f = Fmt.fraction(ms, limit)
        val name = Apps.label(this, pkg)
        val id = 100 + (pkg.hashCode() and 0xFFFF)
        if (f >= 0.7f && f < 1f && !Store.notified(this, "warn", pkg)) {
            Store.setNotified(this, "warn", pkg)
            alert(id, "70% of today's $name limit used", "${Fmt.short(ms)} of ${limit}m. Maybe wrap up soon?")
        }
        if (f >= 1f && !Store.notified(this, "limit", pkg)) {
            Store.setNotified(this, "limit", pkg)
            Store.setNotified(this, "warn", pkg)
            alert(id, "Daily $name limit reached", "You've spent ${Fmt.short(ms)} on $name today. Time to close it.")
        }
    }

    private fun summaryText(): String {
        val apps = Store.tracked(this).size
        val opens = Store.totalOpens(this)
        return "Today: ${Fmt.short(Store.totalMs(this))} across $apps ${if (apps == 1) "app" else "apps"} · " +
            "$opens ${if (opens == 1) "open" else "opens"}"
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun buildNotif(text: String): Notification =
        Notification.Builder(this, CH_TRACK)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Screen time")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(openAppIntent())
            .build()

    private fun alert(id: Int, title: String, text: String) {
        val n = Notification.Builder(this, CH_ALERT)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()
        nm.notify(id, n)
    }

    private fun createChannels() {
        nm.createNotificationChannel(
            NotificationChannel(CH_TRACK, "Live tracking", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shows today's total time on tracked apps"
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_ALERT, "Limit alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Warns at 70% and 100% of each app's daily limit"
            }
        )
    }
}
