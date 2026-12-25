package com.example.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.PrayerCalculator
import com.example.data.PreferencesRepository
import com.example.model.AlertSettings
import com.example.model.AsrSchool
import com.example.model.AzanSoundMode
import com.example.model.DndSettings
import com.example.model.PrayerId
import com.example.model.PrayerTimetable
import com.example.widget.NamazHomeWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Plays selected Azan audio (built-in soft/dawn chimes, system sound, or user-chosen MP3/OGG/WAV).
 */
object AzanAudioPlayer {
    @Volatile
    private var mediaPlayer: MediaPlayer? = null

    fun play(
        context: Context,
        alerts: AlertSettings,
        isFajr: Boolean,
        onComplete: (() -> Unit)? = null
    ) {
        stop()
        if (alerts.soundMode == AzanSoundMode.VIBRATE_ONLY) {
            onComplete?.invoke()
            return
        }

        val appCtx = context.applicationContext
        val uri: Uri? = when (alerts.soundMode) {
            AzanSoundMode.SOFT_CHIME -> {
                if (isFajr && alerts.useSeparateFajrSound) {
                    Uri.parse("android.resource://${appCtx.packageName}/${R.raw.azan_chime_fajr}")
                } else {
                    Uri.parse("android.resource://${appCtx.packageName}/${R.raw.azan_chime_soft}")
                }
            }
            AzanSoundMode.FAJR_CHIME -> {
                Uri.parse("android.resource://${appCtx.packageName}/${R.raw.azan_chime_fajr}")
            }
            AzanSoundMode.CUSTOM_AUDIO -> {
                val chosen = if (isFajr && alerts.useSeparateFajrSound && alerts.customFajrAudioUri.isNotBlank()) {
                    alerts.customFajrAudioUri
                } else {
                    alerts.customAudioUri
                }
                if (chosen.isNotBlank()) Uri.parse(chosen)
                else Uri.parse("android.resource://${appCtx.packageName}/${R.raw.azan_chime_soft}")
            }
            AzanSoundMode.SYSTEM_DEFAULT -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            AzanSoundMode.VIBRATE_ONLY -> null
        }

        if (uri == null) {
            onComplete?.invoke()
            return
        }

        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(appCtx, uri)
                setOnCompletionListener {
                    stop()
                    onComplete?.invoke()
                }
                setOnErrorListener { _, _, _ ->
                    stop()
                    onComplete?.invoke()
                    true
                }
                prepareAsync()
                setOnPreparedListener { start() }
            }
            mediaPlayer = mp
        } catch (_: Exception) {
            stop()
            onComplete?.invoke()
        }
    }

    fun stop() {
        val current = mediaPlayer
        mediaPlayer = null
        try {
            current?.stop()
        } catch (_: Exception) {
        }
        try {
            current?.release()
        } catch (_: Exception) {
        }
    }
}

object AzanNotificationHelper {
    const val CHANNEL_ID = "namaz_azan_alerts_v2"
    const val EXTRA_PRAYER_NAME = "extra_prayer_name"
    const val EXTRA_LOCATION = "extra_location"
    const val EXTRA_IS_FAJR = "extra_is_fajr"
    const val ACTION_STOP_AZAN = "com.example.action.STOP_AZAN"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_desc)
                enableVibration(true)
                // Audio is handled directly by AzanAudioPlayer so custom Azan/chimes never double-play
                setSound(null, null)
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
        val stopIntent = Intent(context, AzanStopReceiver::class.java).apply {
            action = ACTION_STOP_AZAN
        }
        val stopPending = PendingIntent.getBroadcast(
            context,
            991,
            stopIntent,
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
            .addAction(0, "Stop Audio", stopPending)
            .setDeleteIntent(stopPending)
            .build()
        manager.notify(1000 + (prayerName.hashCode() and 0xFF), notif)
    }

    fun hasDndPermission(context: Context): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        return nm.isNotificationPolicyAccessGranted
    }

    fun openDndPermissionSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}

object AzanScheduler {

    private const val DND_START_REQ_BASE = 400
    private const val DND_END_REQ_BASE = 500

    fun scheduleDailyAlerts(
        context: Context,
        timetable: PrayerTimetable,
        alerts: AlertSettings,
        dnd: DndSettings,
        useHanafiAsr: Boolean,
        locationName: String
    ) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        cancelAll(context, alarmManager)
        AzanNotificationHelper.ensureChannel(context)

        val now = Calendar.getInstance()
        val isFriday = now.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY

        val dailyEntries = listOf(
            Quad(PrayerId.FAJR, timetable.fajrStart, alerts.fajr, dnd.fajr),
            Quad(
                if (isFriday) PrayerId.JUMA else PrayerId.ZOHAR,
                timetable.zoharStart,
                if (isFriday) alerts.juma else alerts.zohar,
                if (isFriday) dnd.juma else dnd.zohar
            ),
            Quad(
                PrayerId.ASR,
                if (useHanafiAsr) timetable.asrHanafi else timetable.asrShafai,
                alerts.asr,
                dnd.asr
            ),
            Quad(PrayerId.MAGHRIB, timetable.maghribStart, alerts.maghrib, dnd.maghrib),
            Quad(PrayerId.ISHA, timetable.ishaStart, alerts.isha, dnd.isha)
        )

        dailyEntries.forEach { (prayer, minuteOfDay, alertOn, dndOn) ->
            if (alerts.enabled && alertOn) {
                val trigger = nextOccurrence(now, minuteOfDay)
                val intent = Intent(context, AzanAlarmReceiver::class.java).apply {
                    putExtra(AzanNotificationHelper.EXTRA_PRAYER_NAME, prayer.title)
                    putExtra(AzanNotificationHelper.EXTRA_LOCATION, locationName)
                    putExtra(AzanNotificationHelper.EXTRA_IS_FAJR, prayer == PrayerId.FAJR)
                }
                val pending = PendingIntent.getBroadcast(
                    context,
                    prayer.ordinal + 200,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                scheduleSafe(alarmManager, trigger.timeInMillis, pending)
            }

            if (dnd.enabled && dndOn && AzanNotificationHelper.hasDndPermission(context)) {
                val startMin = PrayerCalculator.wrapMinutes(minuteOfDay + dnd.delayAfterStartMinutes)
                val startTrigger = nextOccurrence(now, startMin)
                val startIntent = Intent(context, DndReceiver::class.java).apply {
                    action = DndReceiver.ACTION_ENABLE_DND
                    putExtra(DndReceiver.EXTRA_DURATION_MIN, dnd.durationMinutes)
                    putExtra(DndReceiver.EXTRA_PRAYER_TITLE, prayer.title)
                }
                val startPending = PendingIntent.getBroadcast(
                    context,
                    DND_START_REQ_BASE + prayer.ordinal,
                    startIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                scheduleSafe(alarmManager, startTrigger.timeInMillis, startPending)
            }
        }
    }

    fun scheduleDndRestore(context: Context, durationMinutes: Int) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val restoreIntent = Intent(context, DndReceiver::class.java).apply {
            action = DndReceiver.ACTION_RESTORE_DND
        }
        val pending = PendingIntent.getBroadcast(
            context,
            DND_END_REQ_BASE,
            restoreIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerMs = System.currentTimeMillis() + durationMinutes.coerceIn(5, 90) * 60_000L
        scheduleSafe(alarmManager, triggerMs, pending)
    }

    private fun nextOccurrence(now: Calendar, minuteOfDay: Int): Calendar {
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, minuteOfDay / 60)
            set(Calendar.MINUTE, minuteOfDay % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (before(now)) add(Calendar.DAY_OF_MONTH, 1)
        }
    }

    private fun scheduleSafe(alarmManager: AlarmManager, triggerAtMs: Long, pending: PendingIntent) {
        try {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
        } catch (_: SecurityException) {
            // Ignored when system restricts alarms
        }
    }

    private fun cancelAll(context: Context, alarmManager: AlarmManager) {
        PrayerId.entries.forEach { prayer ->
            val azanP = PendingIntent.getBroadcast(
                context,
                prayer.ordinal + 200,
                Intent(context, AzanAlarmReceiver::class.java),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (azanP != null) alarmManager.cancel(azanP)

            val dndP = PendingIntent.getBroadcast(
                context,
                DND_START_REQ_BASE + prayer.ordinal,
                Intent(context, DndReceiver::class.java).setAction(DndReceiver.ACTION_ENABLE_DND),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (dndP != null) alarmManager.cancel(dndP)
        }
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}

class AzanAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prayerName = intent.getStringExtra(AzanNotificationHelper.EXTRA_PRAYER_NAME) ?: "Namaz"
        val location = intent.getStringExtra(AzanNotificationHelper.EXTRA_LOCATION).orEmpty()
        val isFajr = intent.getBooleanExtra(AzanNotificationHelper.EXTRA_IS_FAJR, false)
        AzanNotificationHelper.showNotification(context, prayerName, location)
        NamazHomeWidgetProvider.updateAllWidgets(context)

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = PreferencesRepository(context).getSnapshot()
                if (prefs.alerts.enabled) {
                    AzanAudioPlayer.play(context, prefs.alerts, isFajr)
                }
                val loc = prefs.location ?: return@launch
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
                    prefs.dnd,
                    prefs.primaryAsrSchool == AsrSchool.HANAFI,
                    loc.displayName
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class AzanStopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AzanAudioPlayer.stop()
    }
}

class DndReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!AzanNotificationHelper.hasDndPermission(context)) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = PreferencesRepository(context)
                when (intent.action) {
                    ACTION_ENABLE_DND -> {
                        val duration = intent.getIntExtra(EXTRA_DURATION_MIN, 15)
                        val prev = nm.currentInterruptionFilter
                        if (prev != NotificationManager.INTERRUPTION_FILTER_NONE) {
                            repo.savePreviousDndFilter(prev)
                        }
                        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS)
                        AzanScheduler.scheduleDndRestore(context, duration)
                    }
                    ACTION_RESTORE_DND -> {
                        val prev = repo.getPreviousDndFilter()
                            ?: NotificationManager.INTERRUPTION_FILTER_ALL
                        nm.setInterruptionFilter(prev)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_ENABLE_DND = "com.example.action.ENABLE_NAMAZ_DND"
        const val ACTION_RESTORE_DND = "com.example.action.RESTORE_NAMAZ_DND"
        const val EXTRA_DURATION_MIN = "extra_duration_min"
        const val EXTRA_PRAYER_TITLE = "extra_prayer_title"
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        NamazHomeWidgetProvider.updateAllWidgets(context)
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = PreferencesRepository(context).getSnapshot()
                val loc = prefs.location ?: return@launch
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
                    prefs.dnd,
                    prefs.primaryAsrSchool == AsrSchool.HANAFI,
                    loc.displayName
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}
