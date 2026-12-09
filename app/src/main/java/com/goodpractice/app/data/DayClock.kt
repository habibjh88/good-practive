package com.goodpractice.app.data

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * Works out when each "day" of the daily list starts (the cutoff), and when items are due.
 * A day runs from one cutoff to the next, so with a sunset cutoff the day starts at sunset.
 */
object DayClock {

    /** Cutoff time on the calendar date of [date] (only its year/month/day are used). */
    fun cutoffOn(date: Calendar, s: DaySettings): Long {
        val minutes = when {
            s.mode == CutoffMode.FIXED -> s.fixedMin
            s.lat != null && s.lon != null -> return Sun.sunset(date, s.lat, s.lon) ?: atMinute(date, DaySettings.FALLBACK_MIN)
            else -> DaySettings.FALLBACK_MIN
        }
        return atMinute(date, minutes)
    }

    /** Start of the day that contains [now]. */
    fun dayStart(now: Long, s: DaySettings): Long {
        val today = calendar(now)
        val c = cutoffOn(today, s)
        if (now >= c) return c
        today.add(Calendar.DAY_OF_YEAR, -1)
        return cutoffOn(today, s)
    }

    /** First cutoff after [now]. */
    fun nextCutoff(now: Long, s: DaySettings): Long {
        val today = calendar(now)
        val c = cutoffOn(today, s)
        if (now < c) return c
        today.add(Calendar.DAY_OF_YEAR, 1)
        return cutoffOn(today, s)
    }

    /** Key of the day that contains [now], e.g. "2026-12-09" (date on which that day started). */
    fun dayKey(now: Long, s: DaySettings): String {
        val c = calendar(dayStart(now, s))
        return String.format(
            Locale.US, "%04d-%02d-%02d",c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    /** When an item with [remindMin] is due inside the day that starts at [dayStart]. */
    fun occurrence(dayStart: Long, remindMin: Int): Long {
        val c = calendar(dayStart)
        var t = atMinute(c, remindMin)
        if (t < dayStart) {
            c.add(Calendar.DAY_OF_YEAR, 1)
            t = atMinute(c, remindMin)
        }
        return t
    }

    private fun calendar(millis: Long) = Calendar.getInstance().apply { timeInMillis = millis }

    private fun atMinute(date: Calendar, minuteOfDay: Int): Long = (date.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, minuteOfDay / 60); set(Calendar.MINUTE, minuteOfDay % 60)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

/** Sunset time from the NOAA "sunrise equation" (accurate to about a minute). Runs offline. */
object Sun {
    private const val ZENITH = 90.833 // official sunset: sun's upper edge at the horizon, with refraction

    /** Sunset on the local calendar date of [date], or null where the sun doesn't set (polar day/night). */
    fun sunset(date: Calendar, lat: Double, lon: Double): Long? {
        val n = date.get(Calendar.DAY_OF_YEAR)
        val lngHour = lon / 15.0
        val t = n + (18.0 - lngHour) / 24.0
        val m = 0.9856 * t - 3.289
        val l = norm360(m + 1.916 * sinD(m) + 0.020 * sinD(2 * m) + 282.634)
        var ra = norm360(Math.toDegrees(atan(0.91764 * tanD(l))))
        ra += floor(l / 90.0) * 90.0 - floor(ra / 90.0) * 90.0
        ra /= 15.0
        val sinDec = 0.39782 * sinD(l)
        val cosDec = cos(asin(sinDec))
        val cosH = (cosD(ZENITH) - sinDec * sinD(lat)) / (cosDec * cosD(lat))
        if (cosH < -1.0 || cosH > 1.0) return null
        val h = Math.toDegrees(acos(cosH)) / 15.0
        val localMeanTime = h + ra - 0.06571 * t - 6.622
        val utHours = ((localMeanTime - lngHour) % 24.0 + 24.0) % 24.0

        // UT hours on the UTC day with the same date; then shift a day if that lands on another local date.
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(date.get(Calendar.YEAR), date.get(Calendar.MONTH), date.get(Calendar.DAY_OF_MONTH))
        }
        var result = utc.timeInMillis + (utHours * 3_600_000).toLong()
        val local = Calendar.getInstance(date.timeZone)
        repeat(2) {
            local.timeInMillis = result
            val diff = compareDates(local, date)
            if (diff < 0) result += 86_400_000L else if (diff > 0) result -= 86_400_000L
        }
        return result
    }

    private fun compareDates(a: Calendar, b: Calendar): Int {
        val ka = a.get(Calendar.YEAR) * 1000 + a.get(Calendar.DAY_OF_YEAR)
        val kb = b.get(Calendar.YEAR) * 1000 + b.get(Calendar.DAY_OF_YEAR)
        return ka.compareTo(kb)
    }

    private fun norm360(d: Double) = ((d % 360.0) + 360.0) % 360.0
    private fun sinD(d: Double) = sin(Math.toRadians(d))
    private fun cosD(d: Double) = cos(Math.toRadians(d))
    private fun tanD(d: Double) = tan(Math.toRadians(d))
}
