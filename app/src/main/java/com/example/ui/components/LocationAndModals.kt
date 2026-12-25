package com.example.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.data.PrayerCalculator
import com.example.model.AsrSchool
import com.example.model.CalculationMethod
import com.example.model.CitySearchResult
import com.example.model.JamaatTimes
import com.example.model.LocationInfo
import com.example.model.MinuteAdjustments
import com.example.model.PrayerId
import com.example.model.PrayerTimetable
import com.example.model.UserPreferences
import com.example.ui.theme.LocalNamazPalette
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationPickerSheet(
    currentLocation: LocationInfo?,
    searchQuery: String,
    searchResults: List<CitySearchResult>,
    isSearching: Boolean,
    isDetectingGps: Boolean,
    onQueryChange: (String) -> Unit,
    onSelectCity: (CitySearchResult) -> Unit,
    onUseGps: () -> Unit,
    onDismiss: () -> Unit
) {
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
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Location",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_location_sheet")) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cd_close))
                }
            }

            if (currentLocation != null) {
                Text(
                    text = "${currentLocation.displayName}  •  ${
                        String.format(Locale.US, "%.3f°, %.3f°", currentLocation.latitude, currentLocation.longitude)
                    }",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
            }

            Button(
                onClick = {
                    onUseGps()
                    onDismiss()
                },
                enabled = !isDetectingGps,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("use_gps_button")
            ) {
                if (isDetectingGps) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text("Auto-Detect Mobile GPS Location")
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onQueryChange,
                label = { Text("Search city or village") },
                placeholder = { Text("e.g. Khairthal, Delhi, Makkah") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = stringResource(R.string.cd_search)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("city_search_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            if (isSearching) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                ) {
                    items(searchResults) { city ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectCity(city)
                                    onDismiss()
                                }
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = city.shortName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = city.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrayerEditorSheet(
    prayer: PrayerId,
    preferences: UserPreferences,
    timetable: PrayerTimetable?,
    onSaveJamaat: (JamaatTimes) -> Unit,
    onSaveAdjustments: (MinuteAdjustments) -> Unit,
    onToggleAlert: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var jamaat by remember(prayer, preferences.jamaatTimes) { mutableStateOf(preferences.jamaatTimes) }
    var adj by remember(prayer, preferences.adjustments) { mutableStateOf(preferences.adjustments) }
    val alertEnabled = when (prayer) {
        PrayerId.FAJR -> preferences.alerts.fajr
        PrayerId.ZOHAR -> preferences.alerts.zohar
        PrayerId.ASR -> preferences.alerts.asr
        PrayerId.MAGHRIB -> preferences.alerts.maghrib
        PrayerId.ISHA -> preferences.alerts.isha
        PrayerId.JUMA -> preferences.alerts.juma
    }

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
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${prayer.title} Settings",
                    style = MaterialTheme.typography.headlineSmall
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cd_close))
                }
            }

            if (prayer == PrayerId.JUMA) {
                OutlinedTextField(
                    value = jamaat.jumaMain,
                    onValueChange = { jamaat = jamaat.copy(jumaMain = it) },
                    label = { Text("Main Khutba Time (e.g. 01:15)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = jamaat.khutba1,
                    onValueChange = { jamaat = jamaat.copy(khutba1 = it) },
                    label = { Text("Khutba 1 (e.g. 12:45)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = jamaat.khutba2,
                    onValueChange = { jamaat = jamaat.copy(khutba2 = it) },
                    label = { Text("Khutba 2 (e.g. 01:15)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = jamaat.khutba3,
                    onValueChange = { jamaat = jamaat.copy(khutba3 = it) },
                    label = { Text("Khutba 3 (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = jamaat.khutba4,
                    onValueChange = { jamaat = jamaat.copy(khutba4 = it) },
                    label = { Text("Khutba 4 (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                val currentValue = when (prayer) {
                    PrayerId.FAJR -> jamaat.fajr
                    PrayerId.ZOHAR -> jamaat.zohar
                    PrayerId.ASR -> jamaat.asr
                    PrayerId.MAGHRIB -> jamaat.maghrib
                    PrayerId.ISHA -> jamaat.isha
                    PrayerId.JUMA -> ""
                }
                if (prayer == PrayerId.MAGHRIB) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Jamaat follows Maghrib start automatically", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Switch(
                            checked = jamaat.maghribAuto,
                            onCheckedChange = { jamaat = jamaat.copy(maghribAuto = it) }
                        )
                    }
                }
                if (prayer != PrayerId.MAGHRIB || !jamaat.maghribAuto) {
                    OutlinedTextField(
                        value = currentValue,
                        onValueChange = { v ->
                            jamaat = when (prayer) {
                                PrayerId.FAJR -> jamaat.copy(fajr = v)
                                PrayerId.ZOHAR -> jamaat.copy(zohar = v)
                                PrayerId.ASR -> jamaat.copy(asr = v)
                                PrayerId.MAGHRIB -> jamaat.copy(maghrib = v)
                                PrayerId.ISHA -> jamaat.copy(isha = v)
                                PrayerId.JUMA -> jamaat
                            }
                        },
                        label = { Text("Masjid Jamaat Time (e.g. 06:15)") },
                        placeholder = { Text("Leave blank for --:--") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("jamaat_time_input")
                    )
                }

                // Per-prayer minute offset stepper
                val offset = when (prayer) {
                    PrayerId.FAJR -> adj.fajr
                    PrayerId.ZOHAR -> adj.zohar
                    PrayerId.ASR -> adj.asr
                    PrayerId.MAGHRIB -> adj.maghrib
                    PrayerId.ISHA -> adj.isha
                    PrayerId.JUMA -> 0
                }
                val startPreview = timetable?.let {
                    val m = when (prayer) {
                        PrayerId.FAJR -> it.fajrStart
                        PrayerId.ZOHAR -> it.zoharStart
                        PrayerId.ASR -> if (preferences.primaryAsrSchool == AsrSchool.HANAFI) it.asrHanafi else it.asrShafai
                        PrayerId.MAGHRIB -> it.maghribStart
                        PrayerId.ISHA -> it.ishaStart
                        PrayerId.JUMA -> it.zoharStart
                    }
                    PrayerCalculator.formatMinutes(m, preferences.use24HourFormat)
                } ?: "--:--"

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Minute Adjustment", style = MaterialTheme.typography.titleMedium)
                        Text("Start time: $startPreview", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                val next = (offset - 1).coerceIn(-30, 30)
                                adj = updateOffset(adj, prayer, next)
                            }
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "Subtract one minute")
                        }
                        Text(
                            text = if (offset >= 0) "+${offset}m" else "${offset}m",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.width(48.dp),
                            textAlign = TextAlign.Center
                        )
                        IconButton(
                            onClick = {
                                val next = (offset + 1).coerceIn(-30, 30)
                                adj = updateOffset(adj, prayer, next)
                            }
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add one minute")
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Azan alert for ${prayer.title}", style = MaterialTheme.typography.bodyLarge)
                Switch(checked = alertEnabled, onCheckedChange = onToggleAlert)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        onSaveJamaat(jamaat)
                        onSaveAdjustments(adj)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f).testTag("save_prayer_settings_button")
                ) {
                    Text("Save")
                }
            }
        }
    }
}

private fun updateOffset(adj: MinuteAdjustments, prayer: PrayerId, value: Int): MinuteAdjustments {
    return when (prayer) {
        PrayerId.FAJR -> adj.copy(fajr = value)
        PrayerId.ZOHAR -> adj.copy(zohar = value)
        PrayerId.ASR -> adj.copy(asr = value)
        PrayerId.MAGHRIB -> adj.copy(maghrib = value)
        PrayerId.ISHA -> adj.copy(isha = value)
        PrayerId.JUMA -> adj
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    preferences: UserPreferences,
    sourceLabel: String,
    onSaveMasjidName: (String) -> Unit,
    onSelectMethod: (CalculationMethod) -> Unit,
    onSelectAsrSchool: (AsrSchool) -> Unit,
    onSaveHijriOffset: (Int) -> Unit,
    onToggle24Hour: (Boolean) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onToggleHideSystemClock: (Boolean) -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onSaveWallpaperTopOffset: (Int) -> Unit,
    onSetLiveWallpaper: () -> Unit,
    onCheckForUpdates: () -> Unit,
    isCheckingUpdate: Boolean,
    onToggleMasterAlerts: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var masjidInput by remember(preferences.masjidName) { mutableStateOf(preferences.masjidName) }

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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Settings", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "v${BuildConfig.VERSION_NAME} • Source: $sourceLabel",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cd_close))
                }
            }

            Button(
                onClick = {
                    onSetLiveWallpaper()
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_set_wallpaper_button")
            ) {
                Icon(Icons.Default.Wallpaper, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Set as Real-Time Live Wallpaper")
            }

            OutlinedButton(
                onClick = onCheckForUpdates,
                enabled = !isCheckingUpdate,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("check_updates_button")
            ) {
                if (isCheckingUpdate) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text("Check for Updates (v${BuildConfig.VERSION_NAME})")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("Wallpaper Top Spacing", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Adjust to sit cleanly below camera notch or system clock",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            onSaveWallpaperTopOffset((preferences.wallpaperTopOffsetDp - 8).coerceIn(0, 120))
                        }
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Decrease wallpaper top spacing")
                    }
                    Text(
                        text = "${preferences.wallpaperTopOffsetDp}",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.width(36.dp),
                        textAlign = TextAlign.Center
                    )
                    IconButton(
                        onClick = {
                            onSaveWallpaperTopOffset((preferences.wallpaperTopOffsetDp + 8).coerceIn(0, 120))
                        }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Increase wallpaper top spacing")
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            OutlinedTextField(
                value = masjidInput,
                onValueChange = { masjidInput = it },
                label = { Text("Masjid Name") },
                placeholder = { Text("e.g. Purani Masjid") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("masjid_name_input")
            )
            Button(
                onClick = { onSaveMasjidName(masjidInput.uppercase(Locale.getDefault())) },
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("Update Masjid Name")
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text("Asr Calculation School", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AsrSchool.entries.forEach { school ->
                    FilterChip(
                        selected = preferences.primaryAsrSchool == school,
                        onClick = { onSelectAsrSchool(school) },
                        label = { Text(school.displayName) }
                    )
                }
            }

            Text("Calculation Method", style = MaterialTheme.typography.titleMedium)
            CalculationMethod.entries.forEach { method ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectMethod(method) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = preferences.method == method,
                        onClick = { onSelectMethod(method) }
                    )
                    Column(modifier = Modifier.padding(start = 6.dp)) {
                        Text(method.shortName, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            method.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Hijri offset
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Hijri Date Adjustment", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            onSaveHijriOffset((preferences.adjustments.hijriDays - 1).coerceIn(-3, 3))
                        }
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Subtract one Hijri day")
                    }
                    Text(
                        text = if (preferences.adjustments.hijriDays >= 0) {
                            "+${preferences.adjustments.hijriDays}d"
                        } else {
                            "${preferences.adjustments.hijriDays}d"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.width(44.dp),
                        textAlign = TextAlign.Center
                    )
                    IconButton(
                        onClick = {
                            onSaveHijriOffset((preferences.adjustments.hijriDays + 1).coerceIn(-3, 3))
                        }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add one Hijri day")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("Hide Phone Status Bar Clock", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Shows only the app's 7-segment clock fullscreen",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = preferences.hideSystemClock,
                    onCheckedChange = onToggleHideSystemClock
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Keep Screen On (Wall Clock Mode)", style = MaterialTheme.typography.bodyLarge)
                Switch(checked = preferences.keepScreenOn, onCheckedChange = onToggleKeepScreenOn)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("24-Hour Clock Format", style = MaterialTheme.typography.bodyLarge)
                Switch(checked = preferences.use24HourFormat, onCheckedChange = onToggle24Hour)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Dark Olive Theme", style = MaterialTheme.typography.bodyLarge)
                Switch(checked = preferences.darkMode, onCheckedChange = onToggleDarkMode)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Daily Azan Notifications", style = MaterialTheme.typography.bodyLarge)
                Switch(checked = preferences.alerts.enabled, onCheckedChange = onToggleMasterAlerts)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QiblaCompassSheet(
    qiblaDegrees: Double,
    locationLabel: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalNamazPalette.current
    var azimuth by remember { mutableFloatStateOf(0f) }
    var sensorAvailable by remember { mutableStateOf(true) }

    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val displayManager = context.getSystemService(DisplayManager::class.java)
        val accel = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val mag = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        if (accel == null || mag == null) {
            sensorAvailable = false
            return@DisposableEffect onDispose {}
        }

        val gravity = FloatArray(3)
        val geomagnetic = FloatArray(3)
        val rotationMatrix = FloatArray(9)
        val remappedMatrix = FloatArray(9)
        val orientation = FloatArray(3)
        var hasGravity = false
        var hasMag = false

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                    System.arraycopy(event.values, 0, gravity, 0, 3)
                    hasGravity = true
                } else if (event.sensor.type == Sensor.TYPE_MAGNETIC_FIELD) {
                    System.arraycopy(event.values, 0, geomagnetic, 0, 3)
                    hasMag = true
                }
                if (hasGravity && hasMag &&
                    SensorManager.getRotationMatrix(rotationMatrix, null, gravity, geomagnetic)
                ) {
                    val rotation = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
                        ?: Surface.ROTATION_0
                    val (axisX, axisY) = when (rotation) {
                        Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                        Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                        Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                        else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                    }
                    SensorManager.remapCoordinateSystem(rotationMatrix, axisX, axisY, remappedMatrix)
                    SensorManager.getOrientation(remappedMatrix, orientation)
                    val deg = ((Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0).toFloat()
                    // Low-pass smoothing
                    var delta = deg - azimuth
                    if (delta > 180f) delta -= 360f
                    if (delta < -180f) delta += 360f
                    azimuth = (azimuth + delta * 0.18f + 360f) % 360f
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        sensorManager.registerListener(listener, accel, SensorManager.SENSOR_DELAY_GAME)
        sensorManager.registerListener(listener, mag, SensorManager.SENSOR_DELAY_GAME)

        onDispose {
            sensorManager.unregisterListener(listener)
        }
    }

    val diffToQibla = remember(azimuth, qiblaDegrees) {
        var d = (qiblaDegrees.toFloat() - azimuth) % 360f
        if (d > 180f) d -= 360f
        if (d < -180f) d += 360f
        d
    }
    val aligned = abs(diffToQibla) <= 6f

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
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Explore, contentDescription = null, tint = palette.activeCard)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Qibla Compass", style = MaterialTheme.typography.headlineSmall)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cd_close))
                }
            }

            Text(
                text = locationLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Kaaba Bearing: ${qiblaDegrees.roundToInt()}° from North",
                style = MaterialTheme.typography.titleMedium,
                color = if (aligned) palette.activeCard else MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(22.dp))

            Box(
                modifier = Modifier.size(230.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(220.dp)) {
                    val radius = size.minDimension / 2f
                    val center = Offset(size.width / 2f, size.height / 2f)

                    // Outer compass ring
                    drawCircle(
                        color = if (aligned) palette.activeCard else palette.divider,
                        radius = radius,
                        style = Stroke(width = if (aligned) 10f else 6f)
                    )

                    // Rotate ticks with magnetic North
                    rotate(degrees = -azimuth, pivot = center) {
                        for (i in 0 until 36) {
                            val angleRad = Math.toRadians((i * 10 - 90).toDouble())
                            val inner = if (i % 9 == 0) radius - 24f else radius - 12f
                            drawLine(
                                color = if (i == 0) Color(0xFFBA1A1A) else palette.inkSecondary,
                                start = Offset(
                                    center.x + (cos(angleRad) * inner).toFloat(),
                                    center.y + (sin(angleRad) * inner).toFloat()
                                ),
                                end = Offset(
                                    center.x + (cos(angleRad) * (radius - 4f)).toFloat(),
                                    center.y + (sin(angleRad) * (radius - 4f)).toFloat()
                                ),
                                strokeWidth = if (i % 9 == 0) 5f else 2f
                            )
                        }
                    }

                    // Qibla needle
                    rotate(degrees = diffToQibla, pivot = center) {
                        val needle = Path().apply {
                            moveTo(center.x, center.y - radius + 28f)
                            lineTo(center.x - 16f, center.y + 10f)
                            lineTo(center.x + 16f, center.y + 10f)
                            close()
                        }
                        drawPath(needle, color = if (aligned) palette.activeCard else palette.accentGold)
                        drawCircle(
                            color = palette.inkPrimary,
                            radius = 10f,
                            center = center
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (aligned) palette.activeCard else MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 18.dp, vertical = 8.dp)
            ) {
                Text(
                    text = when {
                        !sensorAvailable -> "Compass sensor unavailable — Face ${qiblaDegrees.roundToInt()}° clockwise from North"
                        aligned -> "Aligned with Qibla"
                        diffToQibla > 0 -> "Turn right ${diffToQibla.roundToInt()}°"
                        else -> "Turn left ${abs(diffToQibla).roundToInt()}°"
                    },
                    color = if (aligned) palette.onActiveCard else MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
