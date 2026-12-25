package com.example.ui.components

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.PrayerCalculator
import com.example.model.AlertSettings
import com.example.model.AzanSoundMode
import com.example.model.DndSettings
import com.example.model.LocationInfo
import com.example.model.PrayerTimetable
import com.example.model.UserPreferences
import com.example.notifications.AzanAudioPlayer
import com.example.notifications.AzanNotificationHelper
import com.example.ui.theme.LocalNamazPalette
import com.example.widget.NamazHomeWidgetProvider
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private data class MonthlyRow(
    val dayOfMonth: Int,
    val dayShort: String,
    val isToday: Boolean,
    val sahoor: String,
    val fajr: String,
    val sunrise: String,
    val zohar: String,
    val asrHanafi: String,
    val maghrib: String,
    val isha: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthlyCalendarSheet(
    location: LocationInfo,
    preferences: UserPreferences,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalNamazPalette.current
    val today = remember { Calendar.getInstance() }
    var monthOffset by remember { mutableIntStateOf(0) }
    val use24 = preferences.use24HourFormat

    val targetCal = remember(monthOffset) {
        Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, monthOffset)
        }
    }
    val monthTitle = remember(targetCal) {
        SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(targetCal.time)
    }

    val rows = remember(targetCal, location, preferences.method, preferences.adjustments, use24) {
        val maxDay = targetCal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val sameMonth = targetCal.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
            targetCal.get(Calendar.MONTH) == today.get(Calendar.MONTH)
        val dayFmt = SimpleDateFormat("EEE", Locale.ENGLISH)
        val fmt: (Int) -> String = { PrayerCalculator.formatMinutes(it, use24) }

        (1..maxDay).map { day ->
            val cal = (targetCal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, day) }
            val table = PrayerCalculator.calculate(
                location.latitude,
                location.longitude,
                cal,
                preferences.method,
                preferences.adjustments
            )
            MonthlyRow(
                dayOfMonth = day,
                dayShort = dayFmt.format(cal.time),
                isToday = sameMonth && day == today.get(Calendar.DAY_OF_MONTH),
                sahoor = fmt(table.sahoorEnd),
                fajr = fmt(table.fajrStart),
                sunrise = fmt(table.sunrise),
                zohar = fmt(table.zoharStart),
                asrHanafi = fmt(table.asrHanafi),
                maghrib = fmt(table.maghribStart),
                isha = fmt(table.ishaStart)
            )
        }
    }

    val shareText = remember(rows, monthTitle, location.displayName, preferences.masjidName) {
        buildString {
            appendLine("Namaz Timetable — $monthTitle")
            appendLine("${location.displayName} (${preferences.masjidName})")
            appendLine("Day | Sahoor | Fajr | Sunrise | Zohar | Asr(H) | Maghrib | Isha")
            appendLine("------------------------------------------------------------")
            rows.forEach { r ->
                appendLine(
                    "${"%02d".format(r.dayOfMonth)} ${r.dayShort} | ${r.sahoor} | ${r.fajr} | " +
                        "${r.sunrise} | ${r.zohar} | ${r.asrHanafi} | ${r.maghrib} | ${r.isha}"
                )
            }
        }
    }

    val hScroll = rememberScrollState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Monthly Calendar", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        location.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                IconButton(
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Namaz Timetable - $monthTitle")
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(Intent.createChooser(send, "Share Timetable"))
                    },
                    modifier = Modifier.testTag("share_calendar_button")
                ) {
                    Icon(Icons.Default.Share, contentDescription = stringResource(R.string.cd_share_calendar))
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cd_close))
                }
            }

            // Month navigation
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { monthOffset -= 1 }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
                }
                Text(
                    text = monthTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.activeCard
                )
                IconButton(onClick = { monthOffset += 1 }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(hScroll)
            ) {
                // Header row
                Row(
                    modifier = Modifier
                        .background(palette.activeCard, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                        .padding(vertical = 8.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TableCell("Date", 62.dp, true, palette.onActiveCard)
                    TableCell("Sahoor", 58.dp, true, palette.onActiveCard)
                    TableCell("Fajr", 54.dp, true, palette.onActiveCard)
                    TableCell("Sun", 54.dp, true, palette.onActiveCard)
                    TableCell("Zohar", 56.dp, true, palette.onActiveCard)
                    TableCell("Asr(H)", 58.dp, true, palette.onActiveCard)
                    TableCell("Iftaar", 58.dp, true, palette.onActiveCard)
                    TableCell("Isha", 54.dp, true, palette.onActiveCard)
                }

                LazyColumn(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .width(470.dp)
                ) {
                    items(rows, key = { it.dayOfMonth }) { r ->
                        val bg = if (r.isToday) palette.activeCard.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface
                        val fg = if (r.isToday) palette.activeCard else MaterialTheme.colorScheme.onSurface
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(bg)
                                .padding(vertical = 7.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TableCell("${"%02d".format(r.dayOfMonth)} ${r.dayShort}", 62.dp, r.isToday, fg)
                            TableCell(r.sahoor, 58.dp, r.isToday, fg)
                            TableCell(r.fajr, 54.dp, r.isToday, fg)
                            TableCell(r.sunrise, 54.dp, r.isToday, fg)
                            TableCell(r.zohar, 56.dp, r.isToday, fg)
                            TableCell(r.asrHanafi, 58.dp, r.isToday, fg)
                            TableCell(r.maghrib, 58.dp, r.isToday, fg)
                            TableCell(r.isha, 54.dp, r.isToday, fg)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun TableCell(
    text: String,
    width: androidx.compose.ui.unit.Dp,
    bold: Boolean,
    color: androidx.compose.ui.graphics.Color
) {
    Text(
        text = text,
        modifier = Modifier.width(width),
        fontSize = 12.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        color = color,
        maxLines = 1,
        textAlign = TextAlign.Center,
        style = TextStyle(fontFeatureSettings = "tnum")
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RamadanDuasSheet(
    now: Calendar,
    timetable: PrayerTimetable,
    use24Hour: Boolean,
    showBannerOnHome: Boolean,
    onToggleBanner: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalNamazPalette.current
    val nowSec = now.get(Calendar.HOUR_OF_DAY) * 3600L +
        now.get(Calendar.MINUTE) * 60L +
        now.get(Calendar.SECOND)
    val sahoorSec = timetable.sahoorEnd * 60L
    val iftaarSec = timetable.maghribStart * 60L

    val isBeforeSahoor = nowSec < sahoorSec
    val isBeforeIftaar = nowSec in sahoorSec until iftaarSec
    val sahoorLeft = if (nowSec < sahoorSec) sahoorSec - nowSec else (86400L - nowSec) + sahoorSec
    val iftaarLeft = if (nowSec < iftaarSec) iftaarSec - nowSec else (86400L - nowSec) + iftaarSec
    val fmt: (Int) -> String = { min ->
        val amPm = if (use24Hour) "" else " ${PrayerCalculator.formatAmPm(min)}"
        "${PrayerCalculator.formatMinutes(min, use24Hour)}$amPm"
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.NightsStay, contentDescription = null, tint = palette.activeCard)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sehri, Iftaar & Duas", style = MaterialTheme.typography.headlineSmall)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cd_close))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isBeforeSahoor) palette.activeCard else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Icon(
                            Icons.Default.NightsStay,
                            contentDescription = null,
                            tint = if (isBeforeSahoor) palette.onActiveCard else palette.activeCard,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Sahoor End",
                            fontSize = 12.sp,
                            color = if (isBeforeSahoor) palette.onActiveCard.copy(alpha = 0.88f) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            fmt(timetable.sahoorEnd),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isBeforeSahoor) palette.onActiveCard else MaterialTheme.colorScheme.onSurface,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                        Text(
                            "In ${PrayerCalculator.formatCountdown(sahoorLeft)}",
                            fontSize = 11.sp,
                            color = if (isBeforeSahoor) palette.onActiveCard else palette.activeCard,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isBeforeIftaar) palette.activeCard else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Icon(
                            Icons.Default.WbSunny,
                            contentDescription = null,
                            tint = if (isBeforeIftaar) palette.onActiveCard else palette.accentGold,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Iftaar",
                            fontSize = 12.sp,
                            color = if (isBeforeIftaar) palette.onActiveCard.copy(alpha = 0.88f) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            fmt(timetable.maghribStart),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isBeforeIftaar) palette.onActiveCard else MaterialTheme.colorScheme.onSurface,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                        Text(
                            "In ${PrayerCalculator.formatCountdown(iftaarLeft)}",
                            fontSize = 11.sp,
                            color = if (isBeforeIftaar) palette.onActiveCard else palette.activeCard,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Pin Sehri/Iftaar bar on home screen", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Switch(checked = showBannerOnHome, onCheckedChange = onToggleBanner)
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            DuaCard(
                title = "Sehri (Suhoor) Niyat",
                arabic = "وَبِصَوْمِ غَدٍ نَّوَيْتُ مِنْ شَهْرِ رَمَضَانَ",
                transliteration = "Wa bisawmi ghadin nawaitu min shahri Ramadan.",
                meaning = "I intend to keep the fast for tomorrow in the month of Ramadan."
            )
            DuaCard(
                title = "Iftaar Dua",
                arabic = "اللَّهُمَّ إِنِّي لَكَ صُمْتُ وَبِكَ آمَنْتُ وَعَلَيْكَ تَوَكَّلْتُ وَعَلَى رِزْقِكَ أَفْطَرْتُ",
                transliteration = "Allahumma inni laka sumtu wa bika aamantu wa 'alaika tawakkaltu wa 'ala rizqika aftartu.",
                meaning = "O Allah! I fasted for You, believe in You, trust in You, and break my fast with Your sustenance."
            )
            DuaCard(
                title = "Dua After Azan",
                arabic = "اللَّهُمَّ رَبَّ هَذِهِ الدَّعْوَةِ التَّامَّةِ وَالصَّلَاةِ الْقَائِمَةِ آتِ مُحَمَّدًا الْوَسِيلَةَ وَالْفَضِيلَةَ",
                transliteration = "Allahumma Rabba hadhihid-da'watit-tammah, was-salatil-qa'imah, ati Muhammadanil-wasilata wal-fadilah.",
                meaning = "O Allah, Lord of this perfect call and established prayer, grant Muhammad the highest station and honor."
            )
        }
    }
}

@Composable
private fun DuaCard(
    title: String,
    arabic: String,
    transliteration: String,
    meaning: String
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Text(
                arabic,
                fontSize = 18.sp,
                lineHeight = 28.sp,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(transliteration, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(meaning, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AzanAndDndSheet(
    alerts: AlertSettings,
    dnd: DndSettings,
    onSaveAlerts: (AlertSettings) -> Unit,
    onSaveDnd: (DndSettings) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalNamazPalette.current
    var isTestingAudio by remember { mutableStateOf(false) }
    var hasDndAccess by remember { mutableStateOf(AzanNotificationHelper.hasDndPermission(context)) }

    DisposableEffect(Unit) {
        onDispose { AzanAudioPlayer.stop() }
    }

    val pickRegularAudio = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onSaveAlerts(alerts.copy(soundMode = AzanSoundMode.CUSTOM_AUDIO, customAudioUri = uri.toString()))
        }
    }

    val pickFajrAudio = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onSaveAlerts(
                alerts.copy(
                    soundMode = AzanSoundMode.CUSTOM_AUDIO,
                    customFajrAudioUri = uri.toString(),
                    useSeparateFajrSound = true
                )
            )
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Azan Audio & Auto-Silent", style = MaterialTheme.typography.headlineSmall)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cd_close))
                }
            }

            // Master Azan alert toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Daily Azan Notifications", style = MaterialTheme.typography.titleMedium)
                Switch(
                    checked = alerts.enabled,
                    onCheckedChange = { enable ->
                        if (enable) onRequestNotificationPermission()
                        else onSaveAlerts(alerts.copy(enabled = false))
                    }
                )
            }

            Text("Azan Sound Mode", style = MaterialTheme.typography.titleMedium)
            AzanSoundMode.entries.forEach { mode ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSaveAlerts(alerts.copy(soundMode = mode)) }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = alerts.soundMode == mode,
                        onClick = { onSaveAlerts(alerts.copy(soundMode = mode)) }
                    )
                    Text(mode.displayName, style = MaterialTheme.typography.bodyLarge)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Separate sound for Fajr", style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = alerts.useSeparateFajrSound,
                    onCheckedChange = { onSaveAlerts(alerts.copy(useSeparateFajrSound = it)) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { pickRegularAudio.launch(arrayOf("audio/*")) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (alerts.customAudioUri.isNotBlank()) "Azan Selected" else "Pick Azan MP3", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = { pickFajrAudio.launch(arrayOf("audio/*")) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (alerts.customFajrAudioUri.isNotBlank()) "Fajr Selected" else "Pick Fajr MP3", fontSize = 12.sp)
                }
            }

            Button(
                onClick = {
                    if (isTestingAudio) {
                        AzanAudioPlayer.stop()
                        isTestingAudio = false
                    } else {
                        isTestingAudio = true
                        AzanAudioPlayer.play(context, alerts, isFajr = false) {
                            isTestingAudio = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("test_azan_audio_button")
            ) {
                Icon(
                    if (isTestingAudio) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isTestingAudio) "Stop Audio Preview" else "Test Azan Audio")
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Auto Silent / DND section
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.DoNotDisturbOn, contentDescription = null, tint = palette.activeCard)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Auto Silent (DND) During Namaz", style = MaterialTheme.typography.titleMedium)
            }

            if (!hasDndAccess) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Grant Do Not Disturb access so the phone silences automatically during prayers.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            AzanNotificationHelper.openDndPermissionSettings(context)
                            hasDndAccess = AzanNotificationHelper.hasDndPermission(context)
                        }) {
                            Text("Allow", fontSize = 12.sp)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Enable Auto Silent", style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = dnd.enabled,
                    onCheckedChange = { enable ->
                        hasDndAccess = AzanNotificationHelper.hasDndPermission(context)
                        if (enable && !hasDndAccess) {
                            AzanNotificationHelper.openDndPermissionSettings(context)
                        }
                        onSaveDnd(dnd.copy(enabled = enable))
                    }
                )
            }

            Text("Silent Duration", style = MaterialTheme.typography.bodyLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(10, 15, 20, 30).forEach { mins ->
                    FilterChip(
                        selected = dnd.durationMinutes == mins,
                        onClick = { onSaveDnd(dnd.copy(durationMinutes = mins)) },
                        label = { Text("${mins}m") }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Start Delay after Azan", style = MaterialTheme.typography.bodyLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onSaveDnd(dnd.copy(delayAfterStartMinutes = (dnd.delayAfterStartMinutes - 1).coerceIn(0, 60))) }) {
                        Icon(Icons.Default.Remove, contentDescription = "Decrease DND delay")
                    }
                    Text("${dnd.delayAfterStartMinutes}m", modifier = Modifier.width(40.dp), textAlign = TextAlign.Center)
                    IconButton(onClick = { onSaveDnd(dnd.copy(delayAfterStartMinutes = (dnd.delayAfterStartMinutes + 1).coerceIn(0, 60))) }) {
                        Icon(Icons.Default.Add, contentDescription = "Increase DND delay")
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Home Screen Widget shortcut
            OutlinedButton(
                onClick = {
                    val manager = AppWidgetManager.getInstance(context)
                    val provider = ComponentName(context, NamazHomeWidgetProvider::class.java)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager.isRequestPinAppWidgetSupported) {
                        manager.requestPinAppWidget(provider, null, null)
                    }
                    NamazHomeWidgetProvider.updateAllWidgets(context)
                },
                modifier = Modifier.fillMaxWidth().testTag("pin_widget_button")
            ) {
                Icon(Icons.Default.Widgets, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Add Home Screen Widget")
            }
        }
    }
}
