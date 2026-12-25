package com.example.data

import com.example.model.CalculationMethod
import com.example.model.LocationInfo
import com.example.model.MinuteAdjustments
import com.example.model.PrayerTimetable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class PrayerRepository {

    private val hijriMonths = arrayOf(
        "Muharram ul Haram",
        "Safar ul Muzaffar",
        "Rabi ul Awwal",
        "Rabi ul Akhir",
        "Jumada al-Ula",
        "Jumada al-Thani",
        "Rajab ul Murajjab",
        "Shaban ul Muazzam",
        "Ramadan ul Mubarak",
        "Shawwal ul Mukarram",
        "Zil Qadah",
        "Zil Hijjah"
    )

    fun computeLocal(
        location: LocationInfo,
        calendar: Calendar,
        method: CalculationMethod,
        adjustments: MinuteAdjustments
    ): PrayerTimetable {
        return PrayerCalculator.calculate(
            latitude = location.latitude,
            longitude = location.longitude,
            calendar = calendar,
            method = method,
            adjustments = adjustments,
            sourceLabel = "OFFLINE SOLAR"
        )
    }

    /**
     * Fetches official timings from the public AlAdhan API for exact GPS coordinates,
     * keeping derived sub-timings (Ishraaq, Chaasht, Zawaal, Tahajjud, Sahoor End) consistent.
     */
    suspend fun fetchFromApi(
        location: LocationInfo,
        calendar: Calendar,
        method: CalculationMethod,
        adjustments: MinuteAdjustments
    ): PrayerTimetable? = withContext(Dispatchers.IO) {
        val local = computeLocal(location, calendar, method, adjustments)
        try {
            val dateStr = SimpleDateFormat("dd-MM-yyyy", Locale.US).format(calendar.time)
            val hanafiResp = NetworkModule.alAdhanApi.getTimings(
                dateDdMmYyyy = dateStr,
                latitude = location.latitude,
                longitude = location.longitude,
                method = method.alAdhanId,
                school = 1
            )
            val shafaiResp = runCatching {
                NetworkModule.alAdhanApi.getTimings(
                    dateDdMmYyyy = dateStr,
                    latitude = location.latitude,
                    longitude = location.longitude,
                    method = method.alAdhanId,
                    school = 0
                )
            }.getOrNull()

            val data = hanafiResp.data ?: return@withContext null
            val t = data.timings

            val fajrRaw = PrayerCalculator.parseApiTimeToMinutes(t.fajr) ?: local.fajrStart
            val sunriseRaw = PrayerCalculator.parseApiTimeToMinutes(t.sunrise) ?: local.sunrise
            val dhuhrRaw = PrayerCalculator.parseApiTimeToMinutes(t.dhuhr) ?: local.zoharStart
            val asrHanafiRaw = PrayerCalculator.parseApiTimeToMinutes(t.asr) ?: local.asrHanafi
            val asrShafaiRaw = PrayerCalculator.parseApiTimeToMinutes(shafaiResp?.data?.timings?.asr)
                ?: local.asrShafai
            val sunsetRaw = PrayerCalculator.parseApiTimeToMinutes(t.sunset) ?: local.sunset
            val maghribApiRaw = PrayerCalculator.parseApiTimeToMinutes(t.maghrib) ?: sunsetRaw
            val ishaRaw = PrayerCalculator.parseApiTimeToMinutes(t.isha) ?: local.ishaStart
            val imsakRaw = PrayerCalculator.parseApiTimeToMinutes(t.imsak)

            val fajrMin = PrayerCalculator.wrapMinutes(fajrRaw + adjustments.fajr)
            val zoharMin = PrayerCalculator.wrapMinutes(dhuhrRaw + adjustments.zohar)
            val zawaalMin = PrayerCalculator.wrapMinutes(zoharMin - 5)
            val asrHanafiMin = PrayerCalculator.wrapMinutes(asrHanafiRaw + adjustments.asr)
            val asrShafaiMin = PrayerCalculator.wrapMinutes(asrShafaiRaw + adjustments.asr)
            val maghribBase = if (method == CalculationMethod.KARACHI) {
                sunsetRaw + method.maghribMinutesAfterSunset
            } else {
                maghribApiRaw
            }
            val maghribMin = PrayerCalculator.wrapMinutes(maghribBase + adjustments.maghrib)
            val ishaMin = PrayerCalculator.wrapMinutes(ishaRaw + adjustments.isha)
            val ishraaqMin = PrayerCalculator.wrapMinutes(sunriseRaw + 20)
            val morningSpan = PrayerCalculator.wrapMinutes(zoharMin - sunriseRaw)
            val chaashtMin = PrayerCalculator.wrapMinutes(sunriseRaw + morningSpan / 2)
            val sahoorEndMin = PrayerCalculator.wrapMinutes(
                imsakRaw?.plus(adjustments.fajr) ?: (fajrMin - method.sahoorMinutesBeforeFajr)
            )
            val nightSpan = PrayerCalculator.wrapMinutes(fajrMin - maghribMin)
            val tahajjudMin = PrayerCalculator.wrapMinutes(fajrMin - nightSpan / 3)

            val hijriLabel = if (adjustments.hijriDays == 0) {
                val monthIdx = (data.date.hijri.month.number - 1).coerceIn(0, 11)
                "${data.date.hijri.day} ${hijriMonths[monthIdx]} ${data.date.hijri.year}"
            } else {
                PrayerCalculator.computeHijriDate(calendar, adjustments.hijriDays)
            }

            PrayerTimetable(
                fajrStart = fajrMin,
                sunrise = sunriseRaw,
                ishraaq = ishraaqMin,
                chaasht = chaashtMin,
                zawaal = zawaalMin,
                zoharStart = zoharMin,
                asrShafai = asrShafaiMin,
                asrHanafi = asrHanafiMin,
                sunset = sunsetRaw,
                maghribStart = maghribMin,
                ishaStart = ishaMin,
                tahajjud = tahajjudMin,
                sahoorEnd = sahoorEndMin,
                hijriLabel = hijriLabel,
                sourceLabel = "ALADHAN API",
                qiblaDegrees = local.qiblaDegrees
            )
        } catch (_: Exception) {
            null
        }
    }
}
