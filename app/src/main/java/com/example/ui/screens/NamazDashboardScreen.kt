package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.data.AppUpdateChecker
import com.example.data.PrayerCalculator
import com.example.model.AlertSettings
import com.example.model.AsrSchool
import com.example.model.CalculationMethod
import com.example.model.CitySearchResult
import com.example.model.DndSettings
import com.example.model.JamaatTimes
import com.example.model.LocationStatus
import com.example.model.MinuteAdjustments
import com.example.model.PrayerId
import com.example.model.PrayerTimetable
import com.example.ui.components.AzanAndDndSheet
import com.example.ui.components.LocationPickerSheet
import com.example.ui.components.MonthlyCalendarSheet
import com.example.ui.components.PrayerCard
import com.example.ui.components.PrayerEditorSheet
import com.example.ui.components.PrayerRowItem
import com.example.ui.components.QiblaCompassSheet
import com.example.ui.components.RamadanDuasSheet
import com.example.ui.components.SettingsSheet
import com.example.ui.components.SevenSegmentClock
import com.example.ui.theme.JakartaFontFamily
import com.example.ui.theme.LocalNamazPalette
import com.example.viewmodel.NamazUiState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private const val EMPTY_TIME = "--:--"

@Composable
fun NamazDashboardScreen(
    uiState: NamazUiState,
    onRequestLocationPermission: () -> Unit,
    onRefreshGps: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectCity: (CitySearchResult) -> Unit,
    onSaveMasjidName: (String) -> Unit,
    onSelectMethod: (CalculationMethod) -> Unit,
    onSelectAsrSchool: (AsrSchool) -> Unit,
    onSaveJamaat: (JamaatTimes) -> Unit,
    onSaveAdjustments: (MinuteAdjustments) -> Unit,
    onToggleMasterAlerts: (Boolean) -> Unit,
    onTogglePrayerAlert: (PrayerId, Boolean) -> Unit,
    onSaveAlerts: (AlertSettings) -> Unit,
    onSaveDnd: (DndSettings) -> Unit,
    onToggleRamadanBanner: (Boolean) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onToggle24Hour: (Boolean) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onToggleHideSystemClock: (Boolean) -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onSaveWallpaperTopOffset: (Int) -> Unit,
    onSetLiveWallpaper: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onDismissUpdate: () -> Unit,
    onClearMessage: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalNamazPalette.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showLocationSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showQiblaSheet by remember { mutableStateOf(false) }
    var showCalendarSheet by remember { mutableStateOf(false) }
    var showRamadanSheet by remember { mutableStateOf(false) }
    var showAzanDndSheet by remember { mutableStateOf(false) }
    var editingPrayer by remember { mutableStateOf<PrayerId?>(null) }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        onClearMessage()
    }

    val prefs = uiState.preferences
    val table = uiState.timetable
    val active = uiState.activeInfo
    val use24 = prefs.use24HourFormat
    val now = uiState.now

    // Formatted live clock parts
    val hourNum = if (use24) {
        now.get(Calendar.HOUR_OF_DAY)
    } else {
        val h = now.get(Calendar.HOUR)
        if (h == 0) 12 else h
    }
    val hoursStr = "%02d".format(hourNum)
    val minutesStr = "%02d".format(now.get(Calendar.MINUTE))
    val secondsStr = "%02d".format(now.get(Calendar.SECOND))
    val amPmStr = if (use24) null else if (now.get(Calendar.AM_PM) == Calendar.AM) "AM" else "PM"
    val colonVisible = now.get(Calendar.SECOND) % 2 == 0 || true // Keep crisp steady LED colons like screenshot

    val gregorianDate = remember(now.get(Calendar.DAY_OF_YEAR), now.get(Calendar.YEAR)) {
        SimpleDateFormat("d MMMM, EEE yyyy", Locale.ENGLISH).format(now.time)
    }
    val hijriDate = remember(table?.hijriLabel, now.get(Calendar.DAY_OF_YEAR), prefs.adjustments.hijriDays) {
        table?.hijriLabel ?: PrayerCalculator.computeHijriDate(now, prefs.adjustments.hijriDays)
    }

    val locationLabel = when {
        prefs.location != null -> prefs.location.displayName
        uiState.locationStatus == LocationStatus.DETECTING -> stringResource(R.string.location_detecting)
        uiState.locationStatus == LocationStatus.PERMISSION_REQUIRED -> stringResource(R.string.location_permission_needed)
        else -> stringResource(R.string.location_unavailable)
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = palette.canvas,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .then(
                    if (prefs.hideSystemClock) {
                        Modifier.displayCutoutPadding()
                    } else {
                        Modifier.statusBarsPadding()
                    }
                )
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            val isWide = maxWidth >= 600.dp
            val useScroll = maxHeight < 650.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 10.dp)
                    .padding(top = 8.dp, bottom = 6.dp)
            ) {
                // Header: 7-Segment Live Clock + Dates
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SevenSegmentClock(
                        hours = hoursStr,
                        minutes = minutesStr,
                        seconds = secondsStr,
                        amPm = amPmStr,
                        colonVisible = colonVisible,
                        digitHeight = if (isWide) 40.dp else 32.dp
                    )
                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier.padding(start = 6.dp)
                    ) {
                        Text(
                            text = gregorianDate,
                            fontFamily = JakartaFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            lineHeight = 16.sp,
                            color = palette.inkPrimary,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = hijriDate,
                            fontFamily = JakartaFontFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            color = palette.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Location & Masjid rows
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showLocationSheet = true }
                        .padding(vertical = 2.dp)
                        .testTag("location_header"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocationOn,
                        contentDescription = stringResource(R.string.cd_location_pin),
                        tint = palette.inkPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = locationLabel,
                        fontFamily = JakartaFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        letterSpacing = 0.6.sp,
                        color = palette.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (uiState.locationStatus == LocationStatus.DETECTING || uiState.isSyncingApi) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp).padding(end = 2.dp),
                            strokeWidth = 1.8.dp,
                            color = palette.activeCard
                        )
                    } else {
                        IconButton(
                            onClick = onRequestLocationPermission,
                            modifier = Modifier.testTag("quick_gps_refresh_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = stringResource(R.string.cd_refresh_location),
                                tint = palette.inkSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showSettingsSheet = true }
                        .padding(vertical = 2.dp)
                        .testTag("masjid_header"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Mosque,
                        contentDescription = stringResource(R.string.cd_masjid_icon),
                        tint = palette.inkPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = prefs.masjidName,
                        fontFamily = JakartaFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 12.5.sp,
                        letterSpacing = 0.6.sp,
                        color = palette.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = table?.sourceLabel ?: prefs.method.shortName,
                        fontFamily = JakartaFontFamily,
                        fontSize = 10.sp,
                        letterSpacing = 0.4.sp,
                        color = palette.inkSecondary
                    )
                }

                // First-launch prompt if no location has been obtained yet
                if (prefs.location == null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = palette.activeCard,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.MyLocation,
                                contentDescription = null,
                                tint = palette.onActiveCard,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Enable GPS or search city for exact Namaz times",
                                color = palette.onActiveCard,
                                fontSize = 12.sp,
                                lineHeight = 15.sp,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { showLocationSheet = true },
                                modifier = Modifier.testTag("prompt_search_button")
                            ) {
                                Text("Search", color = palette.onActiveCard, fontSize = 12.sp)
                            }
                            Button(
                                onClick = onRequestLocationPermission,
                                modifier = Modifier.testTag("prompt_gps_button")
                            ) {
                                Text("GPS", fontSize = 12.sp)
                            }
                        }
                    }
                }

                val isRamadanMonth = hijriDate.contains("Ramadan", ignoreCase = true)
                if (table != null && (prefs.showRamadanBanner || isRamadanMonth)) {
                    Spacer(modifier = Modifier.height(6.dp))
                    val nowSec = now.get(Calendar.HOUR_OF_DAY) * 3600L +
                        now.get(Calendar.MINUTE) * 60L +
                        now.get(Calendar.SECOND)
                    val sahoorSec = table.sahoorEnd * 60L
                    val iftaarSec = table.maghribStart * 60L
                    val targetLabel = when {
                        nowSec < sahoorSec -> "Sahoor Ends"
                        nowSec < iftaarSec -> "Iftaar"
                        else -> "Next Sahoor"
                    }
                    val targetLeft = when {
                        nowSec < sahoorSec -> sahoorSec - nowSec
                        nowSec < iftaarSec -> iftaarSec - nowSec
                        else -> (86400L - nowSec) + sahoorSec
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = palette.activeCard.copy(alpha = 0.14f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showRamadanSheet = true }
                            .testTag("ramadan_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.NightsStay,
                                    contentDescription = null,
                                    tint = palette.activeCard,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Sahoor ${PrayerCalculator.formatMinutes(table.sahoorEnd, use24)} • Iftaar ${PrayerCalculator.formatMinutes(table.maghribStart, use24)}",
                                    fontFamily = JakartaFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 11.5.sp,
                                    color = palette.inkPrimary
                                )
                            }
                            Text(
                                text = "$targetLabel: ${PrayerCalculator.formatCountdown(targetLeft)}",
                                fontFamily = JakartaFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                color = palette.activeCard,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 2x3 Prayer Grid
                val gridContent: @Composable () -> Unit = {
                    val fmt: (Int?) -> String = { min ->
                        if (min == null) EMPTY_TIME else PrayerCalculator.formatMinutes(min, use24)
                    }
                    val jam = prefs.jamaatTimes
                    val current = active?.currentPrayer
                    val isHanafi = prefs.primaryAsrSchool == AsrSchool.HANAFI
                    val asrPrimaryMin = if (isHanafi) table?.asrHanafi else table?.asrShafai

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (useScroll) Modifier.height(212.dp) else Modifier.weight(1f)),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PrayerCard(
                            title = stringResource(R.string.prayer_fajr),
                            primaryLabel = stringResource(R.string.label_start),
                            primaryTime = fmt(table?.fajrStart),
                            rows = listOf(
                                PrayerRowItem(stringResource(R.string.label_jamaat), jam.fajr.ifBlank { EMPTY_TIME }),
                                PrayerRowItem(stringResource(R.string.label_qaza_sunrise), fmt(table?.sunrise)),
                                PrayerRowItem(stringResource(R.string.label_ishraaq), fmt(table?.ishraaq)),
                                PrayerRowItem(stringResource(R.string.label_chaasht), fmt(table?.chaasht))
                            ),
                            isActive = current == PrayerId.FAJR,
                            testTag = "card_fajr",
                            onClick = { editingPrayer = PrayerId.FAJR },
                            modifier = Modifier.weight(1f).fillMaxSize()
                        )
                        PrayerCard(
                            title = stringResource(R.string.prayer_zohar),
                            primaryLabel = stringResource(R.string.label_start),
                            primaryTime = fmt(table?.zoharStart),
                            rows = listOf(
                                PrayerRowItem(stringResource(R.string.label_jamaat), jam.zohar.ifBlank { EMPTY_TIME }),
                                PrayerRowItem(stringResource(R.string.label_zawaal), fmt(table?.zawaal)),
                                PrayerRowItem(stringResource(R.string.label_qaza_hanafi), fmt(table?.asrHanafi)),
                                PrayerRowItem(stringResource(R.string.label_qaza_shafai), fmt(table?.asrShafai))
                            ),
                            isActive = current == PrayerId.ZOHAR,
                            testTag = "card_zohar",
                            onClick = { editingPrayer = PrayerId.ZOHAR },
                            modifier = Modifier.weight(1f).fillMaxSize()
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (useScroll) Modifier.height(212.dp) else Modifier.weight(1f)),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PrayerCard(
                            title = stringResource(R.string.prayer_asr),
                            primaryLabel = stringResource(R.string.label_start),
                            primaryTime = fmt(asrPrimaryMin),
                            rows = listOf(
                                PrayerRowItem(stringResource(R.string.label_jamaat), jam.asr.ifBlank { EMPTY_TIME }),
                                PrayerRowItem(stringResource(R.string.label_start_hanafi), fmt(table?.asrHanafi)),
                                PrayerRowItem(stringResource(R.string.label_start_shafai), fmt(table?.asrShafai)),
                                PrayerRowItem(stringResource(R.string.label_qaza), fmt(table?.sunset))
                            ),
                            isActive = current == PrayerId.ASR,
                            testTag = "card_asr",
                            onClick = { editingPrayer = PrayerId.ASR },
                            modifier = Modifier.weight(1f).fillMaxSize()
                        )
                        PrayerCard(
                            title = stringResource(R.string.prayer_maghrib),
                            primaryLabel = stringResource(R.string.label_start),
                            primaryTime = fmt(table?.maghribStart),
                            rows = listOf(
                                PrayerRowItem(
                                    stringResource(R.string.label_jamaat),
                                    if (jam.maghribAuto) fmt(table?.maghribStart) else jam.maghrib.ifBlank { EMPTY_TIME }
                                ),
                                PrayerRowItem(stringResource(R.string.label_sunset), fmt(table?.sunset)),
                                PrayerRowItem(stringResource(R.string.label_iftaar), fmt(table?.maghribStart)),
                                PrayerRowItem(stringResource(R.string.label_qaza), fmt(table?.ishaStart))
                            ),
                            isActive = current == PrayerId.MAGHRIB,
                            testTag = "card_maghrib",
                            onClick = { editingPrayer = PrayerId.MAGHRIB },
                            modifier = Modifier.weight(1f).fillMaxSize()
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (useScroll) Modifier.height(212.dp) else Modifier.weight(1f)),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PrayerCard(
                            title = stringResource(R.string.prayer_isha),
                            primaryLabel = stringResource(R.string.label_start),
                            primaryTime = fmt(table?.ishaStart),
                            rows = listOf(
                                PrayerRowItem(stringResource(R.string.label_jamaat), jam.isha.ifBlank { EMPTY_TIME }),
                                PrayerRowItem(stringResource(R.string.label_qaza), fmt(table?.fajrStart)),
                                PrayerRowItem(stringResource(R.string.label_tahajjud), fmt(table?.tahajjud)),
                                PrayerRowItem(stringResource(R.string.label_sahoor_end), fmt(table?.sahoorEnd))
                            ),
                            isActive = current == PrayerId.ISHA,
                            testTag = "card_isha",
                            onClick = { editingPrayer = PrayerId.ISHA },
                            modifier = Modifier.weight(1f).fillMaxSize()
                        )
                        PrayerCard(
                            title = stringResource(R.string.prayer_juma),
                            primaryLabel = stringResource(R.string.label_khutba),
                            primaryTime = jam.jumaMain.ifBlank { EMPTY_TIME },
                            rows = listOf(
                                PrayerRowItem(stringResource(R.string.label_khutba_1), jam.khutba1.ifBlank { EMPTY_TIME }),
                                PrayerRowItem(stringResource(R.string.label_khutba_2), jam.khutba2.ifBlank { EMPTY_TIME }),
                                PrayerRowItem(stringResource(R.string.label_khutba_3), jam.khutba3.ifBlank { EMPTY_TIME }),
                                PrayerRowItem(stringResource(R.string.label_khutba_4), jam.khutba4.ifBlank { EMPTY_TIME })
                            ),
                            isActive = current == PrayerId.JUMA,
                            testTag = "card_juma",
                            onClick = { editingPrayer = PrayerId.JUMA },
                            modifier = Modifier.weight(1f).fillMaxSize()
                        )
                    }
                }

                if (useScroll) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                    ) {
                        gridContent()
                    }
                } else {
                    Column(modifier = Modifier.weight(1f)) {
                        gridContent()
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Compact Bottom Utility & Next-Prayer Countdown Bar
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = palette.barBackground,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            val nextText = if (active != null) {
                                "Next: ${active.nextPrayer.title} at ${
                                    PrayerCalculator.formatMinutes(active.nextPrayerTimeMinutes, use24)
                                } ${if (!use24) PrayerCalculator.formatAmPm(active.nextPrayerTimeMinutes) else ""}".trim()
                            } else {
                                "Waiting for location"
                            }
                            Text(
                                text = nextText,
                                fontFamily = JakartaFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.5.sp,
                                color = palette.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (active != null) {
                                    "In ${PrayerCalculator.formatCountdown(active.secondsUntilNext)}"
                                } else {
                                    "Tap card for Jamaat"
                                },
                                fontFamily = JakartaFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.sp,
                                color = palette.activeCard,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { showCalendarSheet = true },
                                enabled = prefs.location != null,
                                modifier = Modifier.testTag("calendar_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CalendarMonth,
                                    contentDescription = stringResource(R.string.cd_monthly_calendar),
                                    tint = if (prefs.location != null) palette.inkPrimary else palette.inkSecondary.copy(alpha = 0.4f),
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            IconButton(
                                onClick = { showRamadanSheet = true },
                                enabled = table != null,
                                modifier = Modifier.testTag("ramadan_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NightsStay,
                                    contentDescription = stringResource(R.string.cd_ramadan_duas),
                                    tint = if (table != null) palette.inkPrimary else palette.inkSecondary.copy(alpha = 0.4f),
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            IconButton(
                                onClick = { showQiblaSheet = true },
                                enabled = table != null,
                                modifier = Modifier.testTag("qibla_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Explore,
                                    contentDescription = stringResource(R.string.cd_qibla),
                                    tint = if (table != null) palette.inkPrimary else palette.inkSecondary.copy(alpha = 0.4f),
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            IconButton(
                                onClick = onSetLiveWallpaper,
                                modifier = Modifier.testTag("set_wallpaper_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Wallpaper,
                                    contentDescription = stringResource(R.string.cd_set_wallpaper),
                                    tint = palette.activeCard,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            IconButton(
                                onClick = { showAzanDndSheet = true },
                                modifier = Modifier.testTag("alerts_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (prefs.alerts.enabled || prefs.dnd.enabled) {
                                        Icons.Default.NotificationsActive
                                    } else {
                                        Icons.Default.NotificationsOff
                                    },
                                    contentDescription = stringResource(R.string.cd_azan_alerts),
                                    tint = if (prefs.alerts.enabled || prefs.dnd.enabled) palette.activeCard else palette.inkSecondary,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            IconButton(
                                onClick = { showSettingsSheet = true },
                                modifier = Modifier.testTag("settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = stringResource(R.string.cd_settings),
                                    tint = palette.inkPrimary,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLocationSheet) {
        LocationPickerSheet(
            currentLocation = prefs.location,
            searchQuery = uiState.searchQuery,
            searchResults = uiState.searchResults,
            isSearching = uiState.isSearching,
            isDetectingGps = uiState.locationStatus == LocationStatus.DETECTING,
            onQueryChange = onSearchQueryChange,
            onSelectCity = onSelectCity,
            onUseGps = onRequestLocationPermission,
            onDismiss = { showLocationSheet = false }
        )
    }

    editingPrayer?.let { prayer ->
        PrayerEditorSheet(
            prayer = prayer,
            preferences = prefs,
            timetable = table,
            onSaveJamaat = onSaveJamaat,
            onSaveAdjustments = onSaveAdjustments,
            onToggleAlert = { onTogglePrayerAlert(prayer, it) },
            onDismiss = { editingPrayer = null }
        )
    }

    if (showSettingsSheet) {
        SettingsSheet(
            preferences = prefs,
            sourceLabel = table?.sourceLabel ?: "OFFLINE SOLAR",
            onSaveMasjidName = onSaveMasjidName,
            onSelectMethod = onSelectMethod,
            onSelectAsrSchool = onSelectAsrSchool,
            onSaveHijriOffset = { days ->
                onSaveAdjustments(prefs.adjustments.copy(hijriDays = days))
            },
            onToggle24Hour = onToggle24Hour,
            onToggleDarkMode = onToggleDarkMode,
            onToggleHideSystemClock = onToggleHideSystemClock,
            onToggleKeepScreenOn = onToggleKeepScreenOn,
            onSaveWallpaperTopOffset = onSaveWallpaperTopOffset,
            onSetLiveWallpaper = onSetLiveWallpaper,
            onCheckForUpdates = onCheckForUpdates,
            isCheckingUpdate = uiState.isCheckingUpdate,
            onToggleMasterAlerts = onToggleMasterAlerts,
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showQiblaSheet && table != null) {
        QiblaCompassSheet(
            qiblaDegrees = table.qiblaDegrees,
            locationLabel = prefs.location?.displayName ?: "",
            onDismiss = { showQiblaSheet = false }
        )
    }

    if (showCalendarSheet && prefs.location != null) {
        MonthlyCalendarSheet(
            location = prefs.location,
            preferences = prefs,
            onDismiss = { showCalendarSheet = false }
        )
    }

    if (showRamadanSheet && table != null) {
        RamadanDuasSheet(
            now = now,
            timetable = table,
            use24Hour = use24,
            showBannerOnHome = prefs.showRamadanBanner,
            onToggleBanner = onToggleRamadanBanner,
            onDismiss = { showRamadanSheet = false }
        )
    }

    if (showAzanDndSheet) {
        AzanAndDndSheet(
            alerts = prefs.alerts,
            dnd = prefs.dnd,
            onSaveAlerts = onSaveAlerts,
            onSaveDnd = onSaveDnd,
            onRequestNotificationPermission = onRequestNotificationPermission,
            onDismiss = { showAzanDndSheet = false }
        )
    }

    uiState.availableUpdate?.let { update ->
        AlertDialog(
            onDismissRequest = onDismissUpdate,
            title = { Text("Update Available (${update.latestTag})") },
            text = {
                Text(
                    "Installed: v${BuildConfig.VERSION_NAME}\n" +
                        "New Version: v${update.latestVersionName}\n\n" +
                        "Tap Update Now to download and install directly without losing your saved Masjid or Jamaat settings."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        AppUpdateChecker.downloadAndInstallApk(context, update)
                        onDismissUpdate()
                    },
                    modifier = Modifier.testTag("update_now_button")
                ) {
                    Text("Update Now")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            AppUpdateChecker.openInBrowser(context, update.releasePageUrl)
                            onDismissUpdate()
                        }
                    ) {
                        Text("Browser")
                    }
                    TextButton(onClick = onDismissUpdate) {
                        Text("Later")
                    }
                }
            }
        )
    }
}
