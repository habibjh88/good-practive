package com.goodpractice.app.data

import java.util.Calendar

enum class Repeat { ONCE, DAILY }

/**
 * A plan to be reminded of.
 * [remindAt] is the next time it rings (for DAILY it moves forward after each ring).
 * [endAt] is optional: for ONCE it is just shown; for DAILY no reminders are made after it.
 * [ringing] = the sticky notification is showing; only the plan list can clear it.
 */
data class Plan(
    val id: Int,
    val title: String,
    val note: String,
    val remindAt: Long,
    val endAt: Long?,
    val repeat: Repeat,
    val enabled: Boolean,
    val ringing: Boolean = false,
    val lastFiredAt: Long = 0L,
) {
    fun hasUpcoming(now: Long = System.currentTimeMillis()): Boolean =
        enabled && remindAt > now && !(repeat == Repeat.DAILY && endAt != null && remindAt > endAt)

    companion object {
        /** Moves a daily time forward one day at a time until it is in the future (DST-safe). */
        fun rollDaily(time: Long, now: Long): Long {
            if (time > now) return time
            val cal = Calendar.getInstance().apply { timeInMillis = time }
            while (cal.timeInMillis <= now) cal.add(Calendar.DAY_OF_YEAR, 1)
            return cal.timeInMillis
        }
    }
}

/** Blocks [packages] every day from [startMin] to [endMin] (minutes after midnight; may cross midnight). */
data class BlockRule(
    val id: Int,
    val name: String,
    val packages: List<String>,
    val startMin: Int,
    val endMin: Int,
    val enabled: Boolean,
) {
    fun inWindow(minuteOfDay: Int): Boolean = when {
        startMin == endMin -> true // whole day
        startMin < endMin -> minuteOfDay in startMin until endMin
        else -> minuteOfDay >= startMin || minuteOfDay < endMin // crosses midnight
    }

    fun isBlockingNow(cal: Calendar = Calendar.getInstance()): Boolean =
        enabled && inWindow(cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE))

    companion object {
        val PACKAGE_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")
    }
}

/** An item of the daily list: checked "done" for the current day, unchecked again when a new day starts. */
data class DailyItem(
    val id: Int,
    val title: String,
    /** Optional time of day (minutes after midnight) when the list rings again for this item. */
    val remindMin: Int?,
    /** Free text with more details. */
    val note: String = "",
    /** [DayClock.dayKey] of the day it was done; done today when it equals the current key. */
    val doneKey: String? = null,
    /** Images / PDFs with more details. */
    val attachments: List<Attachment> = emptyList(),
)

enum class CutoffMode { SUNSET, FIXED }

/** When a new day of the daily list starts. Sunset needs a location; until then [FALLBACK_MIN] is used. */
data class DaySettings(
    val mode: CutoffMode = CutoffMode.SUNSET,
    val fixedMin: Int = 4 * 60,
    val lat: Double? = null,
    val lon: Double? = null,
) {
    companion object {
        const val FALLBACK_MIN = 18 * 60
    }
}
