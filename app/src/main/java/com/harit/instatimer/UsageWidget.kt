package com.harit.instatimer

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.widget.RemoteViews

/** Home screen widget: ring with today's total across all tracked apps, plus number of opens. */
class UsageWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        updateAll(context)
    }

    companion object {
        fun updateAll(c: Context) {
            val mgr = AppWidgetManager.getInstance(c)
            val ids = mgr.getAppWidgetIds(ComponentName(c, UsageWidget::class.java))
            if (ids.isEmpty()) return

            val ms = Store.totalMs(c)
            val limit = Store.totalLimitMin(c)
            val opens = Store.totalOpens(c)

            val bmp = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)
            Draw.ring(Canvas(bmp), 300f, 300f, ms, limit)

            val v = RemoteViews(c.packageName, R.layout.widget)
            v.setImageViewBitmap(R.id.w_ring, bmp)
            v.setTextViewText(R.id.w_time, Fmt.short(ms))
            v.setTextViewText(R.id.w_sub, "of ${Fmt.short(limit * 60_000L)}")
            v.setTextViewText(R.id.w_opens, "$opens ${if (opens == 1) "open" else "opens"}")
            val pi = PendingIntent.getActivity(
                c, 1, Intent(c, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            v.setOnClickPendingIntent(R.id.w_root, pi)
            mgr.updateAppWidget(ids, v)
        }
    }
}
