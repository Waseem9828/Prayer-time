package com.example

import com.example.data.PrayerCalculator
import com.example.model.CalculationMethod
import com.example.model.PrayerId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

class PrayerCalculatorTest {

    @Test
    fun khairthalDec25_2026_matchesExpectedKarachiTimings() {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")).apply {
            set(2026, Calendar.DECEMBER, 25, 19, 5, 1)
            set(Calendar.MILLISECOND, 0)
        }
        val table = PrayerCalculator.calculate(
            latitude = 27.8016,
            longitude = 76.6256,
            calendar = cal,
            method = CalculationMethod.KARACHI
        )

        // Compare within +/- 2 minutes of the screenshot's Khairthal timings
        assertClose("Fajr", 5 * 60 + 48, table.fajrStart, 2)
        assertClose("Sunrise", 7 * 60 + 12, table.sunrise, 2)
        assertClose("Ishraaq", 7 * 60 + 32, table.ishraaq, 2)
        assertClose("Zohar", 12 * 60 + 23, table.zoharStart, 2)
        assertClose("Zawaal", 12 * 60 + 18, table.zawaal, 2)
        assertClose("Asr Shafai", 15 * 60 + 16, table.asrShafai, 3)
        assertClose("Asr Hanafi", 15 * 60 + 59, table.asrHanafi, 3)
        assertClose("Sunset", 17 * 60 + 35, table.sunset, 2)
        assertClose("Maghrib", 17 * 60 + 38, table.maghribStart, 2)
        assertClose("Isha", 18 * 60 + 59, table.ishaStart, 2)
        assertClose("Sahoor End", 5 * 60 + 38, table.sahoorEnd, 2)

        val active = PrayerCalculator.resolveActivePrayer(table, cal, useHanafiAsr = true)
        assertEquals(PrayerId.ISHA, active.currentPrayer)
        assertEquals(PrayerId.FAJR, active.nextPrayer)
        assertTrue(active.secondsUntilNext > 0)

        // Qibla from Khairthal (~268° West)
        assertTrue(table.qiblaDegrees in 260.0..275.0)
    }

    private fun assertClose(label: String, expectedMin: Int, actualMin: Int, tolerance: Int) {
        val diff = abs(expectedMin - actualMin)
        assertTrue(
            "$label mismatch: expected ${PrayerCalculator.formatMinutes(expectedMin, true)} " +
                "but got ${PrayerCalculator.formatMinutes(actualMin, true)} (diff=$diff min)",
            diff <= tolerance
        )
    }
}
