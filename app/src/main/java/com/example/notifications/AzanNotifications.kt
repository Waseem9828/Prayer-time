package com.example.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.PrayerCalculator
import com.example.data.PreferencesRepository
import com.example.model.AlertSettings
import com.example.model.AsrSchool
import com.example.model.PrayerId
import com.example.model.PrayerTimetable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

object AzanNotificationHelper {
    const val CHANNEL_ID = "namaz_azan_alerts"
    const val EXTRA_PRAYER_NAME = "extra_prayer_name"
    const val EXTRA_LOCATION = "extra_location"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return
            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_desc)
                enableVibration(true)
                setSound(soundUri, attrs)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun showNotification(context: Context, prayerName: String, locationLabel: String) {
        ensureChannel(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            context,
            prayerName.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val body = if (locationLabel.isNotBlank()) {
            "It is time for $prayerName Azan ($locationLabel)"
        } else {
            "It is time for $prayerName Azan"
        }
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_namaz_emblem)
            .setContentTitle("$prayerName Time")
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPending)
            .build()
        manager.notify(1000 + (prayerName.hashCode() and 0xFF), notif)
    }
}

object AzanScheduler {

    fun scheduleDailyAlerts(
        context: Context,
        timetable: PrayerTimetable,
        alerts: AlertSettings,
        useHanafiAsr: Boolean,
        locationName: String
    ) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        cancelAll(context, alarmManager)
        if (!alerts.enabled) return

        AzanNotificationHelper.ensureChannel(context)
        val now = Calendar.getInstance()
        val isFriday = now.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY

        val items = listOf(
            Triple(PrayerId.FAJR, timetable.fajrStart, alerts.fajr),
            Triple(
                if (isFriday) PrayerId.JUMA else PrayerId.ZOHAR,
                timetable.zoharStart,
                if (isFriday) alerts.juma else alerts.zohar
            ),
            Triple(
                PrayerId.ASR,
                if (useHanafiAsr) timetable.asrHanafi else timetable.asrShafai,
                alerts.asr
            ),
            Triple(PrayerId.MAGHRIB, timetable.maghribStart, alerts.maghrib),
            Triple(PrayerId.ISHA, timetable.ishaStart, alerts.isha)
        )

        items.forEach { (prayer, minuteOfDay, enabled) ->
            if (!enabled) return@forEach
            val trigger = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, minuteOfDay / 60)
                set(Calendar.MINUTE, minuteOfDay % 60)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (before(now)) {
                    add(Calendar.DAY_OF_MONTH, 1)
                }
            }
            val intent = Intent(context, AzanAlarmReceiver::class.java).apply {
                putExtra(AzanNotificationHelper.EXTRA_PRAYER_NAME, prayer.title)
                putExtra(AzanNotificationHelper.EXTRA_LOCATION, locationName)
            }
            val pending = PendingIntent.getBroadcast(
                context,
                prayer.ordinal + 200,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            try {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    trigger.timeInMillis,
                    pending
                )
            } catch (_: SecurityException) {
                // Ignore if system restricts alarms
            }
        }
    }

    private fun cancelAll(context: Context, alarmManager: AlarmManager) {
        PrayerId.entries.forEach { prayer ->
            val intent = Intent(context, AzanAlarmReceiver::class.java)
            val pending = PendingIntent.getBroadcast(
                context,
                prayer.ordinal + 200,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pending != null) {
                alarmManager.cancel(pending)
            }
        }
    }
}

class AzanAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prayerName = intent.getStringExtra(AzanNotificationHelper.EXTRA_PRAYER_NAME) ?: "Namaz"
        val location = intent.getStringExtra(AzanNotificationHelper.EXTRA_LOCATION).orEmpty()
        AzanNotificationHelper.showNotification(context, prayerName, location)

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = PreferencesRepository(context).getSnapshot()
                val loc = prefs.location ?: return@launch
                if (!prefs.alerts.enabled) return@launch
                val tomorrow = Calendar.getInstance()
                val table = PrayerCalculator.calculate(
                    loc.latitude,
                    loc.longitude,
                    tomorrow,
                    prefs.method,
                    prefs.adjustments
                )
                AzanScheduler.scheduleDailyAlerts(
                    context,
                    table,
                    prefs.alerts,
                    prefs.primaryAsrSchool == AsrSchool.HANAFI,
                    loc.displayName
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = PreferencesRepository(context).getSnapshot()
                val loc = prefs.location ?: return@launch
                if (!prefs.alerts.enabled) return@launch
                val table = PrayerCalculator.calculate(
                    loc.latitude,
                    loc.longitude,
                    Calendar.getInstance(),
                    prefs.method,
                    prefs.adjustments
                )
                AzanScheduler.scheduleDailyAlerts(
                    context,
                    table,
                    prefs.alerts,
                    prefs.primaryAsrSchool == AsrSchool.HANAFI,
                    loc.displayName
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}
