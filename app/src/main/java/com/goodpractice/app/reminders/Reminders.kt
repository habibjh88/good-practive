package com.goodpractice.app.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.goodpractice.app.data.Plan
import com.goodpractice.app.data.Repeat
import com.goodpractice.app.data.Store
import com.goodpractice.app.ui.MainActivity

/** All plan state changes go through here so alarms and notifications stay in step with the list. */
object Reminders {

    fun save(context: Context, plan: Plan, old: Plan?) {
        val now = System.currentTimeMillis()
        var p = plan
        if (old != null && old.remindAt != p.remindAt) p = p.copy(ringing = false)
        if (p.repeat == Repeat.DAILY) p = p.copy(remindAt = Plan.rollDaily(p.remindAt, now))
        Store.upsertPlan(p)
        schedule(context, p)
        if (p.ringing) Notifier.show(context, p, silent = true) else Notifier.cancel(context, p.id)
    }

    /** @return false when a one-time plan's time has passed and the user must pick a new one. */
    fun setEnabled(context: Context, plan: Plan, on: Boolean): Boolean {
        val now = System.currentTimeMillis()
        if (!on) {
            val p = plan.copy(enabled = false, ringing = false)
            Store.upsertPlan(p)
            cancelAlarm(context, p.id)
            Notifier.cancel(context, p.id)
            return true
        }
        var p = plan.copy(enabled = true)
        if (p.repeat == Repeat.DAILY) {
            p = p.copy(remindAt = Plan.rollDaily(p.remindAt, now))
        } else if (p.remindAt <= now) {
            return false
        }
        Store.upsertPlan(p)
        schedule(context, p)
        return true
    }

    /** "Stop alert" from the plan list: clears the sticky notification, keeps future repeats. */
    fun stopAlert(context: Context, plan: Plan) {
        Store.upsertPlan(plan.copy(ringing = false))
        Notifier.cancel(context, plan.id)
    }

    fun delete(context: Context, plan: Plan) {
        cancelAlarm(context, plan.id)
        Notifier.cancel(context, plan.id)
        Store.deletePlan(plan.id)
    }

    /** Called when the alarm goes off (or on boot for a reminder missed while the phone was off). */
    fun fire(context: Context, plan: Plan) {
        val now = System.currentTimeMillis()
        var p = plan.copy(ringing = true, lastFiredAt = now)
        if (p.repeat == Repeat.DAILY) p = p.copy(remindAt = Plan.rollDaily(plan.remindAt, now))
        Store.upsertPlan(p)
        schedule(context, p)
        Notifier.show(context, p, silent = false)
    }

    /** After boot, app update, clock change or app start: re-arm alarms, re-post sticky notifications. */
    fun restoreAll(context: Context) {
        val now = System.currentTimeMillis()
        Store.plans.value.forEach { p ->
            when {
                p.enabled && !p.ringing && p.remindAt <= now && p.lastFiredAt < p.remindAt -> fire(context, p)
                p.ringing -> {
                    schedule(context, p)
                    Notifier.show(context, p, silent = true)
                }
                else -> schedule(context, p)
            }
        }
    }

    fun schedule(context: Context, plan: Plan) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = alarmIntent(context, plan.id)
        if (!plan.hasUpcoming()) {
            am.cancel(pi)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
            // Fallback: may be a few minutes late. The Setup tab asks for exact alarms.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, plan.remindAt, pi)
            return
        }
        val show = PendingIntent.getActivity(
            context, plan.id, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        am.setAlarmClock(AlarmManager.AlarmClockInfo(plan.remindAt, show), pi)
    }

    private fun cancelAlarm(context: Context, id: Int) {
        context.getSystemService(AlarmManager::class.java).cancel(alarmIntent(context, id))
    }

    private fun alarmIntent(context: Context, id: Int): PendingIntent = PendingIntent.getBroadcast(
        context, id,
        Intent(context, AlarmReceiver::class.java).putExtra(AlarmReceiver.EXTRA_ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
