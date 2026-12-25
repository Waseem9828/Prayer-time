package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AlertSettings
import com.example.model.AsrSchool
import com.example.model.CalculationMethod
import com.example.model.JamaatTimes
import com.example.model.LocationInfo
import com.example.model.MinuteAdjustments
import com.example.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.namazDataStore by preferencesDataStore(name = "namaz_time_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val LAT = doublePreferencesKey("lat")
        val LNG = doublePreferencesKey("lng")
        val LOC_NAME = stringPreferencesKey("loc_name")
        val LOC_MANUAL = booleanPreferencesKey("loc_manual")

        val MASJID_NAME = stringPreferencesKey("masjid_name")
        val METHOD = stringPreferencesKey("calc_method")
        val ASR_SCHOOL = stringPreferencesKey("asr_school")
        val USE_24H = booleanPreferencesKey("use_24h")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val HIDE_SYSTEM_CLOCK = booleanPreferencesKey("hide_system_clock")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val WALLPAPER_TOP_OFFSET = intPreferencesKey("wallpaper_top_offset_dp")

        val JAM_FAJR = stringPreferencesKey("jam_fajr")
        val JAM_ZOHAR = stringPreferencesKey("jam_zohar")
        val JAM_ASR = stringPreferencesKey("jam_asr")
        val JAM_MAGHRIB_AUTO = booleanPreferencesKey("jam_maghrib_auto")
        val JAM_MAGHRIB = stringPreferencesKey("jam_maghrib")
        val JAM_ISHA = stringPreferencesKey("jam_isha")
        val JAM_JUMA_MAIN = stringPreferencesKey("jam_juma_main")
        val JAM_KHUTBA_1 = stringPreferencesKey("jam_khutba_1")
        val JAM_KHUTBA_2 = stringPreferencesKey("jam_khutba_2")
        val JAM_KHUTBA_3 = stringPreferencesKey("jam_khutba_3")
        val JAM_KHUTBA_4 = stringPreferencesKey("jam_khutba_4")

        val ADJ_FAJR = intPreferencesKey("adj_fajr")
        val ADJ_ZOHAR = intPreferencesKey("adj_zohar")
        val ADJ_ASR = intPreferencesKey("adj_asr")
        val ADJ_MAGHRIB = intPreferencesKey("adj_maghrib")
        val ADJ_ISHA = intPreferencesKey("adj_isha")
        val ADJ_HIJRI = intPreferencesKey("adj_hijri")

        val ALERTS_ENABLED = booleanPreferencesKey("alerts_enabled")
        val ALERT_FAJR = booleanPreferencesKey("alert_fajr")
        val ALERT_ZOHAR = booleanPreferencesKey("alert_zohar")
        val ALERT_ASR = booleanPreferencesKey("alert_asr")
        val ALERT_MAGHRIB = booleanPreferencesKey("alert_maghrib")
        val ALERT_ISHA = booleanPreferencesKey("alert_isha")
        val ALERT_JUMA = booleanPreferencesKey("alert_juma")
    }

    val preferencesFlow: Flow<UserPreferences> = context.namazDataStore.data.map { p ->
        val lat = p[Keys.LAT]
        val lng = p[Keys.LNG]
        val locName = p[Keys.LOC_NAME]
        val location = if (lat != null && lng != null && !locName.isNullOrBlank()) {
            LocationInfo(lat, lng, locName, p[Keys.LOC_MANUAL] ?: false)
        } else {
            null
        }

        val method = runCatching {
            CalculationMethod.valueOf(p[Keys.METHOD] ?: CalculationMethod.KARACHI.name)
        }.getOrDefault(CalculationMethod.KARACHI)

        val school = runCatching {
            AsrSchool.valueOf(p[Keys.ASR_SCHOOL] ?: AsrSchool.HANAFI.name)
        }.getOrDefault(AsrSchool.HANAFI)

        UserPreferences(
            location = location,
            masjidName = p[Keys.MASJID_NAME] ?: "LOCAL MASJID",
            method = method,
            primaryAsrSchool = school,
            use24HourFormat = p[Keys.USE_24H] ?: false,
            darkMode = p[Keys.DARK_MODE] ?: false,
            hideSystemClock = p[Keys.HIDE_SYSTEM_CLOCK] ?: true,
            keepScreenOn = p[Keys.KEEP_SCREEN_ON] ?: false,
            wallpaperTopOffsetDp = p[Keys.WALLPAPER_TOP_OFFSET] ?: 28,
            jamaatTimes = JamaatTimes(
                fajr = p[Keys.JAM_FAJR] ?: "",
                zohar = p[Keys.JAM_ZOHAR] ?: "",
                asr = p[Keys.JAM_ASR] ?: "",
                maghribAuto = p[Keys.JAM_MAGHRIB_AUTO] ?: true,
                maghrib = p[Keys.JAM_MAGHRIB] ?: "",
                isha = p[Keys.JAM_ISHA] ?: "",
                jumaMain = p[Keys.JAM_JUMA_MAIN] ?: "",
                khutba1 = p[Keys.JAM_KHUTBA_1] ?: "",
                khutba2 = p[Keys.JAM_KHUTBA_2] ?: "",
                khutba3 = p[Keys.JAM_KHUTBA_3] ?: "",
                khutba4 = p[Keys.JAM_KHUTBA_4] ?: ""
            ),
            adjustments = MinuteAdjustments(
                fajr = p[Keys.ADJ_FAJR] ?: 0,
                zohar = p[Keys.ADJ_ZOHAR] ?: 0,
                asr = p[Keys.ADJ_ASR] ?: 0,
                maghrib = p[Keys.ADJ_MAGHRIB] ?: 0,
                isha = p[Keys.ADJ_ISHA] ?: 0,
                hijriDays = p[Keys.ADJ_HIJRI] ?: 0
            ),
            alerts = AlertSettings(
                enabled = p[Keys.ALERTS_ENABLED] ?: false,
                fajr = p[Keys.ALERT_FAJR] ?: true,
                zohar = p[Keys.ALERT_ZOHAR] ?: true,
                asr = p[Keys.ALERT_ASR] ?: true,
                maghrib = p[Keys.ALERT_MAGHRIB] ?: true,
                isha = p[Keys.ALERT_ISHA] ?: true,
                juma = p[Keys.ALERT_JUMA] ?: true
            )
        )
    }

    suspend fun getSnapshot(): UserPreferences = preferencesFlow.first()

    suspend fun saveLocation(location: LocationInfo) {
        context.namazDataStore.edit { p ->
            p[Keys.LAT] = location.latitude
            p[Keys.LNG] = location.longitude
            p[Keys.LOC_NAME] = location.displayName
            p[Keys.LOC_MANUAL] = location.isManual
        }
    }

    suspend fun saveMasjidName(name: String) {
        context.namazDataStore.edit { p ->
            p[Keys.MASJID_NAME] = name.trim().ifEmpty { "LOCAL MASJID" }
        }
    }

    suspend fun saveMethod(method: CalculationMethod) {
        context.namazDataStore.edit { p -> p[Keys.METHOD] = method.name }
    }

    suspend fun saveAsrSchool(school: AsrSchool) {
        context.namazDataStore.edit { p -> p[Keys.ASR_SCHOOL] = school.name }
    }

    suspend fun save24HourFormat(use24Hour: Boolean) {
        context.namazDataStore.edit { p -> p[Keys.USE_24H] = use24Hour }
    }

    suspend fun saveDarkMode(darkMode: Boolean) {
        context.namazDataStore.edit { p -> p[Keys.DARK_MODE] = darkMode }
    }

    suspend fun saveHideSystemClock(hide: Boolean) {
        context.namazDataStore.edit { p -> p[Keys.HIDE_SYSTEM_CLOCK] = hide }
    }

    suspend fun saveKeepScreenOn(keepOn: Boolean) {
        context.namazDataStore.edit { p -> p[Keys.KEEP_SCREEN_ON] = keepOn }
    }

    suspend fun saveWallpaperTopOffsetDp(dpValue: Int) {
        context.namazDataStore.edit { p -> p[Keys.WALLPAPER_TOP_OFFSET] = dpValue.coerceIn(0, 120) }
    }

    suspend fun saveJamaatTimes(jamaat: JamaatTimes) {
        context.namazDataStore.edit { p ->
            p[Keys.JAM_FAJR] = jamaat.fajr
            p[Keys.JAM_ZOHAR] = jamaat.zohar
            p[Keys.JAM_ASR] = jamaat.asr
            p[Keys.JAM_MAGHRIB_AUTO] = jamaat.maghribAuto
            p[Keys.JAM_MAGHRIB] = jamaat.maghrib
            p[Keys.JAM_ISHA] = jamaat.isha
            p[Keys.JAM_JUMA_MAIN] = jamaat.jumaMain
            p[Keys.JAM_KHUTBA_1] = jamaat.khutba1
            p[Keys.JAM_KHUTBA_2] = jamaat.khutba2
            p[Keys.JAM_KHUTBA_3] = jamaat.khutba3
            p[Keys.JAM_KHUTBA_4] = jamaat.khutba4
        }
    }

    suspend fun saveAdjustments(adjustments: MinuteAdjustments) {
        context.namazDataStore.edit { p ->
            p[Keys.ADJ_FAJR] = adjustments.fajr
            p[Keys.ADJ_ZOHAR] = adjustments.zohar
            p[Keys.ADJ_ASR] = adjustments.asr
            p[Keys.ADJ_MAGHRIB] = adjustments.maghrib
            p[Keys.ADJ_ISHA] = adjustments.isha
            p[Keys.ADJ_HIJRI] = adjustments.hijriDays
        }
    }

    suspend fun saveAlerts(alerts: AlertSettings) {
        context.namazDataStore.edit { p ->
            p[Keys.ALERTS_ENABLED] = alerts.enabled
            p[Keys.ALERT_FAJR] = alerts.fajr
            p[Keys.ALERT_ZOHAR] = alerts.zohar
            p[Keys.ALERT_ASR] = alerts.asr
            p[Keys.ALERT_MAGHRIB] = alerts.maghrib
            p[Keys.ALERT_ISHA] = alerts.isha
            p[Keys.ALERT_JUMA] = alerts.juma
        }
    }
}
