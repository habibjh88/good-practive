package com.goodpractice.app.data

import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

/** Checks sunset against published times (timeanddate.com / NOAA) within a few minutes. */
class SunTest {

    private fun sunsetMinute(tz: String, y: Int, m: Int, d: Int, lat: Double, lon: Double): Int {
        val zone = TimeZone.getTimeZone(tz)
        val date = Calendar.getInstance(zone).apply { clear(); set(y, m - 1, d, 12, 0) }
        val t = Sun.sunset(date, lat, lon)!!
        val c = Calendar.getInstance(zone).apply { timeInMillis = t }
        assertTrue("sunset must be on the same local date", c.get(Calendar.DAY_OF_MONTH) == d)
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
    }

    private fun near(actual: Int, h: Int, min: Int) =
        assertTrue("got ${actual / 60}:${actual % 60}, want $h:$min", abs(actual - (h * 60 + min)) <= 3)

    @Test fun dhakaDecember() = near(sunsetMinute("Asia/Dhaka", 2026, 12, 9, 23.81, 90.41), 17, 12)
    @Test fun dhakaJune() = near(sunsetMinute("Asia/Dhaka", 2026, 6, 21, 23.81, 90.41), 18, 49)
    @Test fun londonDecember() = near(sunsetMinute("Europe/London", 2026, 12, 9, 51.51, -0.13), 15, 51)
    @Test fun losAngelesDecember() = near(sunsetMinute("America/Los_Angeles", 2026, 12, 9, 34.05, -118.24), 16, 44)
    @Test fun sydneyDecember() = near(sunsetMinute("Australia/Sydney", 2026, 12, 9, -33.87, 151.21), 19, 58)

    @Test fun polarNightHasNoSunset() {
        val date = Calendar.getInstance(TimeZone.getTimeZone("Europe/Oslo")).apply { clear(); set(2026, 11, 21, 12, 0) }
        assertTrue(Sun.sunset(date, 78.22, 15.65) == null) // Svalbard
    }
}
