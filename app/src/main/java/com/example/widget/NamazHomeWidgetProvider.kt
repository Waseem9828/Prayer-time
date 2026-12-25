package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.PrayerCalculator
import com.example.data.PreferencesRepository
import com.example.model.AsrSchool
import com.example.model.PrayerId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

class NamazHomeWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                appWidgetIds.forEach { id ->
                    updateSingleWidget(context, appWidgetManager, id)
                }
            } finally {
                pending.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_WIDGET) {
            updateAllWidgets(context)
        }
    }

    private suspend fun updateSingleWidget(
        context: Context,
        manager: AppWidgetManager,
        widgetId: Int
    ) {
        val prefs = PreferencesRepository(context).getSnapshot()
        val views = RemoteViews(context.packageName, R.layout.widget_namaz_timetable)

        // Tap root to open main app
        val openPending = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, openPending)

        // Tap refresh button
        val refreshIntent = Intent(context, NamazHomeWidgetProvider::class.java).apply {
            action = ACTION_REFRESH_WIDGET
        }
        val refreshPending = PendingIntent.getBroadcast(
            context,
            1,
            refreshIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshPending)

        val loc = prefs.location
        if (loc == null) {
            views.setTextViewText(R.id.widget_next_title, "Namaz Time")
            views.setTextViewText(R.id.widget_location, "Tap to enable GPS location")
            views.setTextViewText(R.id.widget_next_time, "--:--")
            manager.updateAppWidget(widgetId, views)
            return
        }

        val now = Calendar.getInstance()
        val table = PrayerCalculator.calculate(
            loc.latitude,
            loc.longitude,
            now,
            prefs.method,
            prefs.adjustments
        )
        val isHanafi = prefs.primaryAsrSchool == AsrSchool.HANAFI
        val active = PrayerCalculator.resolveActivePrayer(table, now, isHanafi)
        val use24 = prefs.use24HourFormat
        val fmt: (Int) -> String = { PrayerCalculator.formatMinutes(it, use24) }
        val amPm = if (use24) "" else " ${PrayerCalculator.formatAmPm(active.nextPrayerTimeMinutes)}"

        views.setTextViewText(R.id.widget_next_title, "Next: ${active.nextPrayer.title}")
        views.setTextViewText(R.id.widget_location, "${loc.displayName} • ${prefs.masjidName}")
        views.setTextViewText(R.id.widget_next_time, "${fmt(active.nextPrayerTimeMinutes)}$amPm")

        val items = listOf(
            Triple(PrayerId.FAJR, R.id.cell_fajr, Pair(R.id.lbl_fajr, R.id.val_fajr) to table.fajrStart),
            Triple(PrayerId.ZOHAR, R.id.cell_zohar, Pair(R.id.lbl_zohar, R.id.val_zohar) to table.zoharStart),
            Triple(
                PrayerId.ASR,
                R.id.cell_asr,
                Pair(R.id.lbl_asr, R.id.val_asr) to (if (isHanafi) table.asrHanafi else table.asrShafai)
            ),
            Triple(PrayerId.MAGHRIB, R.id.cell_maghrib, Pair(R.id.lbl_maghrib, R.id.val_maghrib) to table.maghribStart),
            Triple(PrayerId.ISHA, R.id.cell_isha, Pair(R.id.lbl_isha, R.id.val_isha) to table.ishaStart)
        )

        val current = if (active.currentPrayer == PrayerId.JUMA) PrayerId.ZOHAR else active.currentPrayer
        items.forEach { (id, cellRes, textAndTime) ->
            val (lblRes, valRes) = textAndTime.first
            val timeMin = textAndTime.second
            val isActive = id == current
            views.setInt(
                cellRes,
                "setBackgroundResource",
                if (isActive) R.drawable.widget_cell_active else R.drawable.widget_cell_idle
            )
            views.setTextViewText(valRes, fmt(timeMin))
            views.setTextColor(lblRes, if (isActive) 0xEBFFFFFF.toInt() else 0xFF4C5338.toInt())
            views.setTextColor(valRes, if (isActive) 0xFFFFFFFF.toInt() else 0xFF1A1D12.toInt())
        }

        manager.updateAppWidget(widgetId, views)
    }

    companion object {
        const val ACTION_REFRESH_WIDGET = "com.example.widget.REFRESH_NAMAZ_WIDGET"

        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, NamazHomeWidgetProvider::class.java)
            )
            if (ids.isEmpty()) return
            val intent = Intent(context, NamazHomeWidgetProvider::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            }
            context.sendBroadcast(intent)
        }
    }
}
