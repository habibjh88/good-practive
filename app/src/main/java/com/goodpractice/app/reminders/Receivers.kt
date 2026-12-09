package com.goodpractice.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.goodpractice.app.data.Store

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(EXTRA_ID, -1)
        val plan = Store.plan(id) ?: return
        if (!plan.enabled) return
        val now = System.currentTimeMillis()
        if (plan.remindAt > now + 30_000) { // stale alarm for an edited plan
            Reminders.schedule(context, plan)
            return
        }
        if (plan.lastFiredAt >= plan.remindAt) return // already rang for this time
        Reminders.fire(context, plan)
    }

    companion object {
        const val EXTRA_ID = "plan_id"
    }
}

/** The user swiped the notification away (possible on Android 14+). Put it back while the plan still rings. */
class DismissReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AlarmReceiver.EXTRA_ID, -1)
        if (id == DailyList.NOTIFICATION_ID) {
            DailyList.refresh(context, alert = false)
            return
        }
        val plan = Store.plan(id) ?: return
        if (plan.ringing) Notifier.show(context, plan, silent = true)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                Reminders.restoreAll(context)
                DailyList.check(context, fromAlarm = false)
            }
        }
    }
}
