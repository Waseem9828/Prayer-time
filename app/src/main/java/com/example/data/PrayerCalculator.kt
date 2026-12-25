package com.example.data

import com.example.model.ActivePrayerInfo
import com.example.model.CalculationMethod
import com.example.model.MinuteAdjustments
import com.example.model.PrayerId
import com.example.model.PrayerTimetable
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/**
 * Pure Kotlin astronomical prayer time engine (Meeus solar algorithm).
 * Produces accurate local solar times offline for any latitude, longitude, date, and timezone.
 */
object PrayerCalculator {

    private const val KAABA_LAT = 21.422487
    private const val KAABA_LNG = 39.826206

    private val HIJRI_MONTHS = arrayOf(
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

    fun calculate(
        latitude: Double,
        longitude: Double,
        calendar: Calendar,
        method: CalculationMethod,
        adjustments: MinuteAdjustments = MinuteAdjustments(),
        sourceLabel: String = "AUTO SOLAR"
    ): PrayerTimetable {
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH) + 1
        val day = calendar.get(Calendar.DAY_OF_MONTH)
        val tzOffsetHours = calendar.timeZone.getOffset(calendar.timeInMillis) / 3_600_000.0

        val jd = julianDate(year, month, day) - longitude / (15.0 * 24.0)

        // Initial seed times in fractional days (0..1)
        val dhuhrBase = computeMidDay(jd, 0.5)
        val sunriseHours = computeTime(jd, 0.25, latitude, 90.833, ccw = true)
        val sunsetHours = computeTime(jd, 0.75, latitude, 90.833, ccw = false)
        val fajrHours = computeTime(jd, 0.2, latitude, 90.0 + method.fajrAngle, ccw = true)
        val asrShafaiHours = computeAsr(jd, 0.55, latitude, shadowFactor = 1.0)
        val asrHanafiHours = computeAsr(jd, 0.65, latitude, shadowFactor = 2.0)

        val dhuhrHours = dhuhrBase + 0.0
        val maghribRaw = sunsetHours
        val ishaRaw = if (method.ishaAngle != null) {
            computeTime(jd, 0.8, latitude, 90.0 + method.ishaAngle, ccw = false)
        } else {
            maghribRaw + (method.ishaMinutesAfterMaghrib ?: 90) / 60.0
        }

        val shift = tzOffsetHours - longitude / 15.0

        val fajrMin = wrapMinutes(((fajrHours + shift) * 60.0).roundToInt() + adjustments.fajr)
        val sunriseMin = wrapMinutes(((sunriseHours + shift) * 60.0).roundToInt())
        val zoharMin = wrapMinutes(((dhuhrHours + shift) * 60.0).roundToInt() + adjustments.zohar + 1)
        val zawaalMin = wrapMinutes(zoharMin - 5)
        val asrShafaiMin = wrapMinutes(((asrShafaiHours + shift) * 60.0).roundToInt() + adjustments.asr)
        val asrHanafiMin = wrapMinutes(((asrHanafiHours + shift) * 60.0).roundToInt() + adjustments.asr)
        val sunsetMin = wrapMinutes(((sunsetHours + shift) * 60.0).roundToInt())
        val maghribMin = wrapMinutes(sunsetMin + method.maghribMinutesAfterSunset + adjustments.maghrib)
        val ishaMin = wrapMinutes(((ishaRaw + shift) * 60.0).roundToInt() + adjustments.isha)

        val ishraaqMin = wrapMinutes(sunriseMin + 20)
        // Chaasht (Doha / mid-morning): halfway between sunrise and zawaal (or + ~2 min standard)
        val morningDuration = diffMinutes(sunriseMin, zoharMin)
        val chaashtMin = wrapMinutes(sunriseMin + morningDuration / 2)

        // Sahoor end: Ihtiyaat before Fajr (10 minutes in South Asia/Karachi convention)
        val sahoorEndMin = wrapMinutes(fajrMin - method.sahoorMinutesBeforeFajr)

        // Tahajjud: Last third of the night between Sunset and Fajr (Wait: South Asian timetables use Maghrib->Fajr or Sunset->Fajr)
        val nightMinutes = diffMinutes(maghribMin, fajrMin)
        val tahajjudMin = wrapMinutes(fajrMin - (nightMinutes / 3.0).roundToInt())

        val hijri = computeHijriDate(calendar, adjustments.hijriDays)
        val qibla = calculateQiblaBearing(latitude, longitude)

        return PrayerTimetable(
            fajrStart = fajrMin,
            sunrise = sunriseMin,
            ishraaq = ishraaqMin,
            chaasht = chaashtMin,
            zawaal = zawaalMin,
            zoharStart = zoharMin,
            asrShafai = asrShafaiMin,
            asrHanafi = asrHanafiMin,
            sunset = sunsetMin,
            maghribStart = maghribMin,
            ishaStart = ishaMin,
            tahajjud = tahajjudMin,
            sahoorEnd = sahoorEndMin,
            hijriLabel = hijri,
            sourceLabel = sourceLabel,
            qiblaDegrees = qibla
        )
    }

    fun resolveActivePrayer(
        timetable: PrayerTimetable,
        now: Calendar,
        useHanafiAsr: Boolean
    ): ActivePrayerInfo {
        val currentSec = now.get(Calendar.HOUR_OF_DAY) * 3600L +
            now.get(Calendar.MINUTE) * 60L +
            now.get(Calendar.SECOND)

        val asrStart = if (useHanafiAsr) timetable.asrHanafi else timetable.asrShafai
        val isFriday = now.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY

        val fajrSec = timetable.fajrStart * 60L
        val zoharSec = timetable.zoharStart * 60L
        val asrSec = asrStart * 60L
        val maghribSec = timetable.maghribStart * 60L
        val ishaSec = timetable.ishaStart * 60L

        val (current, next, nextMin, secondsLeft) = when {
            currentSec < fajrSec -> Quad(
                PrayerId.ISHA,
                PrayerId.FAJR,
                timetable.fajrStart,
                fajrSec - currentSec
            )
            currentSec < zoharSec -> Quad(
                PrayerId.FAJR,
                if (isFriday) PrayerId.JUMA else PrayerId.ZOHAR,
                timetable.zoharStart,
                zoharSec - currentSec
            )
            currentSec < asrSec -> Quad(
                if (isFriday) PrayerId.JUMA else PrayerId.ZOHAR,
                PrayerId.ASR,
                asrStart,
                asrSec - currentSec
            )
            currentSec < maghribSec -> Quad(
                PrayerId.ASR,
                PrayerId.MAGHRIB,
                timetable.maghribStart,
                maghribSec - currentSec
            )
            currentSec < ishaSec -> Quad(
                PrayerId.MAGHRIB,
                PrayerId.ISHA,
                timetable.ishaStart,
                ishaSec - currentSec
            )
            else -> Quad(
                PrayerId.ISHA,
                PrayerId.FAJR,
                timetable.fajrStart,
                (86400L - currentSec) + fajrSec
            )
        }

        return ActivePrayerInfo(
            currentPrayer = current,
            nextPrayer = next,
            nextPrayerTimeMinutes = nextMin,
            secondsUntilNext = secondsLeft.coerceAtLeast(0L)
        )
    }

    fun calculateQiblaBearing(latitude: Double, longitude: Double): Double {
        val phi1 = Math.toRadians(latitude)
        val phi2 = Math.toRadians(KAABA_LAT)
        val deltaLambda = Math.toRadians(KAABA_LNG - longitude)
        val y = sin(deltaLambda)
        val x = cos(phi1) * tan(phi2) - sin(phi1) * cos(deltaLambda)
        val deg = Math.toDegrees(atan2(y, x))
        return (deg + 360.0) % 360.0
    }

    fun computeHijriDate(calendar: Calendar, dayOffset: Int = 0): String {
        val adjusted = (calendar.clone() as Calendar).apply {
            add(Calendar.DAY_OF_MONTH, dayOffset)
        }
        return try {
            val icuTz = android.icu.util.TimeZone.getTimeZone(adjusted.timeZone.id)
            val islamic = android.icu.util.IslamicCalendar(icuTz).apply {
                timeInMillis = adjusted.timeInMillis
            }
            val day = islamic.get(android.icu.util.Calendar.DAY_OF_MONTH)
            val monthIndex = islamic.get(android.icu.util.Calendar.MONTH).coerceIn(0, 11)
            val year = islamic.get(android.icu.util.Calendar.YEAR)
            "$day ${HIJRI_MONTHS[monthIndex]} $year"
        } catch (_: Throwable) {
            // Pure math fallback (Kuwaiti tabular algorithm) for non-Android JVM unit tests
            tabularHijri(
                adjusted.get(Calendar.YEAR),
                adjusted.get(Calendar.MONTH) + 1,
                adjusted.get(Calendar.DAY_OF_MONTH)
            )
        }
    }

    private fun tabularHijri(year: Int, month: Int, day: Int): String {
        var y = year
        var m = month
        if (m < 3) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0).toInt()
        val b = 2 - a + floor(a / 4.0).toInt()
        val jd = floor(365.25 * (y + 4716)).toInt() +
            floor(30.6001 * (m + 1)).toInt() + day + b - 1524
        val l0 = jd - 1948440 + 10632
        val n = floor((l0 - 1) / 10631.0).toInt()
        val l1 = l0 - 10631 * n + 354
        val j = (floor((10985 - l1) / 5316.0).toInt()) * (floor((50 * l1) / 17719.0).toInt()) +
            (floor(l1 / 5670.0).toInt()) * (floor((43 * l1) / 15238.0).toInt())
        val l2 = l1 - (floor((30 - j) / 15.0).toInt()) * (floor((17719 * j) / 50.0).toInt()) -
            (floor(j / 16.0).toInt()) * (floor((15238 * j) / 43.0).toInt()) + 29
        val hMonth = floor((24 * l2) / 709.0).toInt()
        val hDay = l2 - floor((709 * hMonth) / 24.0).toInt()
        val hYear = 30 * n + j - 30
        val monthName = HIJRI_MONTHS[(hMonth - 1).coerceIn(0, 11)]
        return "$hDay $monthName $hYear"
    }

    fun formatMinutes(minutes: Int, use24Hour: Boolean = false): String {
        val m = wrapMinutes(minutes)
        val hour24 = m / 60
        val min = m % 60
        return if (use24Hour) {
            "%02d:%02d".format(hour24, min)
        } else {
            val hour12 = when {
                hour24 == 0 -> 12
                hour24 > 12 -> hour24 - 12
                else -> hour24
            }
            "%02d:%02d".format(hour12, min)
        }
    }

    fun formatAmPm(minutes: Int): String {
        val m = wrapMinutes(minutes)
        return if (m < 720) "AM" else "PM"
    }

    fun formatCountdown(totalSeconds: Long): String {
        val s = totalSeconds.coerceAtLeast(0L)
        val hrs = s / 3600L
        val mins = (s % 3600L) / 60L
        val secs = s % 60L
        return when {
            hrs > 0 -> "${hrs}h ${mins}m ${"%02d".format(secs)}s"
            mins > 0 -> "${mins}m ${"%02d".format(secs)}s"
            else -> "${secs}s"
        }
    }

    fun parseApiTimeToMinutes(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.substringBefore(" ").trim()
        val parts = cleaned.split(":")
        if (parts.size < 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        return wrapMinutes(h * 60 + m)
    }

    fun wrapMinutes(minutes: Int): Int {
        val r = minutes % 1440
        return if (r < 0) r + 1440 else r
    }

    private fun diffMinutes(from: Int, to: Int): Int {
        val d = to - from
        return if (d >= 0) d else d + 1440
    }

    private fun julianDate(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    private data class SunPosition(val declinationDeg: Double, val equationOfTimeHours: Double)

    private fun sunPosition(jd: Double): SunPosition {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sinDeg(g) + 0.020 * sinDeg(2 * g))
        val e = 23.439 - 0.00000036 * d
        val ra = atan2Deg(cosDeg(e) * sinDeg(l), cosDeg(l)) / 15.0
        val eqt = q / 15.0 - fixHour(ra)
        val decl = asinDeg(sinDeg(e) * sinDeg(l))
        return SunPosition(decl, eqt)
    }

    private fun computeMidDay(jd: Double, timeFraction: Double): Double {
        val eqt = sunPosition(jd + timeFraction).equationOfTimeHours
        return fixHour(12.0 - eqt)
    }

    private fun computeTime(
        jd: Double,
        timeFraction: Double,
        lat: Double,
        zenithAngle: Double,
        ccw: Boolean
    ): Double {
        val pos = sunPosition(jd + timeFraction)
        val midDay = computeMidDay(jd, timeFraction)
        val numerator = -sinDeg(zenithAngle - 90.0) - sinDeg(lat) * sinDeg(pos.declinationDeg)
        val denominator = cosDeg(lat) * cosDeg(pos.declinationDeg)
        val cosH = (numerator / denominator).coerceIn(-1.0, 1.0)
        val ha = acosDeg(cosH) / 15.0
        return midDay + if (ccw) -ha else ha
    }

    private fun computeAsr(
        jd: Double,
        timeFraction: Double,
        lat: Double,
        shadowFactor: Double
    ): Double {
        val decl = sunPosition(jd + timeFraction).declinationDeg
        val altitude = atanDeg(1.0 / (shadowFactor + tanDeg(abs(lat - decl))))
        val zenith = 90.0 - altitude
        return computeTime(jd, timeFraction, lat, zenith, ccw = false)
    }

    private fun sinDeg(deg: Double) = sin(Math.toRadians(deg))
    private fun cosDeg(deg: Double) = cos(Math.toRadians(deg))
    private fun tanDeg(deg: Double) = tan(Math.toRadians(deg))
    private fun asinDeg(x: Double) = Math.toDegrees(asin(x.coerceIn(-1.0, 1.0)))
    private fun acosDeg(x: Double) = Math.toDegrees(acos(x.coerceIn(-1.0, 1.0)))
    private fun atanDeg(x: Double) = Math.toDegrees(atan(x))
    private fun atan2Deg(y: Double, x: Double) = Math.toDegrees(atan2(y, x))

    private fun fixAngle(a: Double): Double {
        var r = a - 360.0 * floor(a / 360.0)
        if (r < 0) r += 360.0
        return r
    }

    private fun fixHour(h: Double): Double {
        var r = h - 24.0 * floor(h / 24.0)
        if (r < 0) r += 24.0
        return r
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}

fun defaultTimezoneCalendar(): Calendar = Calendar.getInstance(TimeZone.getDefault())
