package com.example.model

enum class PrayerId(val title: String) {
    FAJR("Fajr"),
    ZOHAR("Zohar"),
    ASR("Asr"),
    MAGHRIB("Maghrib"),
    ISHA("Isha"),
    JUMA("Juma")
}

enum class AsrSchool(val displayName: String, val alAdhanSchool: Int) {
    HANAFI("Hanafi", 1),
    SHAFAI("Shafai / Standard", 0)
}

enum class CalculationMethod(
    val displayName: String,
    val shortName: String,
    val alAdhanId: Int,
    val fajrAngle: Double,
    val ishaAngle: Double?,
    val ishaMinutesAfterMaghrib: Int? = null,
    val maghribMinutesAfterSunset: Int = 3,
    val sahoorMinutesBeforeFajr: Int = 10
) {
    KARACHI(
        displayName = "Univ. of Islamic Sciences, Karachi (India/Pak)",
        shortName = "Karachi (18°/18°)",
        alAdhanId = 1,
        fajrAngle = 18.0,
        ishaAngle = 18.0,
        maghribMinutesAfterSunset = 3,
        sahoorMinutesBeforeFajr = 10
    ),
    MWL(
        displayName = "Muslim World League",
        shortName = "MWL (18°/17°)",
        alAdhanId = 3,
        fajrAngle = 18.0,
        ishaAngle = 17.0,
        maghribMinutesAfterSunset = 0,
        sahoorMinutesBeforeFajr = 10
    ),
    ISNA(
        displayName = "Islamic Society of North America",
        shortName = "ISNA (15°/15°)",
        alAdhanId = 2,
        fajrAngle = 15.0,
        ishaAngle = 15.0,
        maghribMinutesAfterSunset = 0,
        sahoorMinutesBeforeFajr = 10
    ),
    UMM_AL_QURA(
        displayName = "Umm Al-Qura University, Makkah",
        shortName = "Makkah (18.5°/90m)",
        alAdhanId = 4,
        fajrAngle = 18.5,
        ishaAngle = null,
        ishaMinutesAfterMaghrib = 90,
        maghribMinutesAfterSunset = 0,
        sahoorMinutesBeforeFajr = 10
    ),
    EGYPT(
        displayName = "Egyptian General Authority of Survey",
        shortName = "Egypt (19.5°/17.5°)",
        alAdhanId = 5,
        fajrAngle = 19.5,
        ishaAngle = 17.5,
        maghribMinutesAfterSunset = 0,
        sahoorMinutesBeforeFajr = 10
    )
}

data class LocationInfo(
    val latitude: Double,
    val longitude: Double,
    val displayName: String,
    val isManual: Boolean = false
)

data class CitySearchResult(
    val displayName: String,
    val shortName: String,
    val latitude: Double,
    val longitude: Double
)

/**
 * All prayer times stored as minutes from midnight in local timezone (0..1439, or wrapped).
 */
data class PrayerTimetable(
    val fajrStart: Int,
    val sunrise: Int,
    val ishraaq: Int,
    val chaasht: Int,
    val zawaal: Int,
    val zoharStart: Int,
    val asrShafai: Int,
    val asrHanafi: Int,
    val sunset: Int,
    val maghribStart: Int,
    val ishaStart: Int,
    val tahajjud: Int,
    val sahoorEnd: Int,
    val hijriLabel: String,
    val sourceLabel: String,
    val qiblaDegrees: Double
)

data class JamaatTimes(
    val fajr: String = "",
    val zohar: String = "",
    val asr: String = "",
    val maghribAuto: Boolean = true,
    val maghrib: String = "",
    val isha: String = "",
    val jumaMain: String = "",
    val khutba1: String = "",
    val khutba2: String = "",
    val khutba3: String = "",
    val khutba4: String = ""
)

data class MinuteAdjustments(
    val fajr: Int = 0,
    val zohar: Int = 0,
    val asr: Int = 0,
    val maghrib: Int = 0,
    val isha: Int = 0,
    val hijriDays: Int = 0
)

enum class AzanSoundMode(val displayName: String) {
    SOFT_CHIME("Soft Melodic Chime"),
    FAJR_CHIME("Gentle Dawn Chime"),
    SYSTEM_DEFAULT("System Notification"),
    CUSTOM_AUDIO("Custom Azan MP3 / Audio"),
    VIBRATE_ONLY("Vibrate Only")
}

data class AlertSettings(
    val enabled: Boolean = false,
    val fajr: Boolean = true,
    val zohar: Boolean = true,
    val asr: Boolean = true,
    val maghrib: Boolean = true,
    val isha: Boolean = true,
    val juma: Boolean = true,
    val soundMode: AzanSoundMode = AzanSoundMode.SOFT_CHIME,
    val customAudioUri: String = "",
    val customFajrAudioUri: String = "",
    val useSeparateFajrSound: Boolean = true
)

data class DndSettings(
    val enabled: Boolean = false,
    val durationMinutes: Int = 15,
    val delayAfterStartMinutes: Int = 0,
    val fajr: Boolean = true,
    val zohar: Boolean = true,
    val asr: Boolean = true,
    val maghrib: Boolean = true,
    val isha: Boolean = true,
    val juma: Boolean = true
)

data class UserPreferences(
    val location: LocationInfo? = null,
    val masjidName: String = "LOCAL MASJID",
    val method: CalculationMethod = CalculationMethod.KARACHI,
    val primaryAsrSchool: AsrSchool = AsrSchool.HANAFI,
    val use24HourFormat: Boolean = false,
    val darkMode: Boolean = false,
    val hideSystemClock: Boolean = true,
    val keepScreenOn: Boolean = false,
    val wallpaperTopOffsetDp: Int = 28,
    val showRamadanBanner: Boolean = false,
    val jamaatTimes: JamaatTimes = JamaatTimes(),
    val adjustments: MinuteAdjustments = MinuteAdjustments(),
    val alerts: AlertSettings = AlertSettings(),
    val dnd: DndSettings = DndSettings()
)

data class ActivePrayerInfo(
    val currentPrayer: PrayerId,
    val nextPrayer: PrayerId,
    val nextPrayerTimeMinutes: Int,
    val secondsUntilNext: Long
)

enum class LocationStatus {
    IDLE,
    DETECTING,
    READY,
    PERMISSION_REQUIRED,
    ERROR
}
