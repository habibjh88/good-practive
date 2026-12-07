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

/**
 * Blocks [packages] every day from [startMin] to [endMin] (minutes after midnight; may cross midnight).
 * While [lockedUntil] is in the future the rule can't be disabled, edited (except adding apps) or deleted.
 */
data class BlockRule(
    val id: Int,
    val name: String,
    val packages: List<String>,
    val startMin: Int,
    val endMin: Int,
    val enabled: Boolean,
    val lockedUntil: Long = 0L,
) {
    fun isLocked(now: Long = System.currentTimeMillis()) = lockedUntil > now

    fun inWindow(minuteOfDay: Int): Boolean = when {
        startMin == endMin -> true // whole day
        startMin < endMin -> minuteOfDay in startMin until endMin
        else -> minuteOfDay >= startMin || minuteOfDay < endMin // crosses midnight
    }

    fun isBlockingNow(cal: Calendar = Calendar.getInstance()): Boolean =
        enabled && inWindow(cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE))

    companion object {
        const val MAX_LOCK_DAYS = 90
        val PACKAGE_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")
    }
}
