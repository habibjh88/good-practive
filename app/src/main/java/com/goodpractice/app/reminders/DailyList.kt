package com.goodpractice.app.reminders

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.goodpractice.app.R
import com.goodpractice.app.data.Attachments
import com.goodpractice.app.data.DailyItem
import com.goodpractice.app.data.DayClock
import com.goodpractice.app.data.Store
import com.goodpractice.app.ui.Fmt
import com.goodpractice.app.ui.Nav

/**
 * The daily list: one sticky notification with the items not done yet today.
 * It rings when a new day starts (the cutoff) and when an unfinished item's time comes,
 * and it stays until every item is checked as done in the app.
 */
object DailyList {
    const val NOTIFICATION_ID = 900_000
    private const val ALARM_REQUEST = 900_001
    private const val MAX_LINES = 3
    private const val ITEM_REQUEST_BASE = 1_000_000

    /** An undone item and when it is due in the current day (null = no time). */
    data class Pending(val item: DailyItem, val dueAt: Long?)

    fun isDone(item: DailyItem, now: Long = System.currentTimeMillis()) =
        item.doneKey == DayClock.dayKey(now, Store.daySettings.value)

    fun setDone(context: Context, item: DailyItem, done: Boolean) {
        val key = if (done) DayClock.dayKey(System.currentTimeMillis(), Store.daySettings.value) else null
        Store.upsertDaily(item.copy(doneKey = key))
        refresh(context, alert = false)
        scheduleNext(context)
    }

    fun save(context: Context, item: DailyItem) {
        Store.upsertDaily(item)
        refresh(context, alert = false)
        scheduleNext(context)
    }

    fun delete(context: Context, item: DailyItem) {
        item.attachments.forEach { Attachments.delete(context, it) }
        Store.deleteDaily(item.id)
        refresh(context, alert = false)
        scheduleNext(context)
    }

    /**
     * Looks at what happened since the last check: a new day started, or an item's time came.
     * [fromAlarm] = called by the alarm, so it may ring; at app start / boot it updates silently.
     */
    fun check(context: Context, fromAlarm: Boolean) {
        val now = System.currentTimeMillis()
        val settings = Store.daySettings.value
        val last = Store.dailyLastCheck.takeIf { it in 1..now } ?: now
        val start = DayClock.dayStart(now, settings)
        val newDay = last < start
        val from = maxOf(last, start)
        val dueNow = pending(now).filter { p -> p.dueAt != null && p.dueAt > from && p.dueAt <= now }
        Store.dailyLastCheck = now
        val alert = fromAlarm && (newDay || dueNow.isNotEmpty())
        refresh(context, alert, dueNow.map { it.item.title })
        scheduleNext(context)
    }

    /** Undone items of the current day, most urgent first: due ones, then upcoming, then untimed. */
    fun pending(now: Long = System.currentTimeMillis()): List<Pending> {
        val start = DayClock.dayStart(now, Store.daySettings.value)
        return Store.daily.value
            .filterNot { isDone(it, now) }
            .map { Pending(it, it.remindMin?.let { m -> DayClock.occurrence(start, m) }) }
            .sortedWith(compareBy<Pending> { it.dueAt == null }.thenBy { it.dueAt ?: 0L }.thenBy { it.item.id })
    }

    @SuppressLint("MissingPermission") // checked in Notifier.canNotify()
    fun refresh(context: Context, alert: Boolean, dueTitles: List<String> = emptyList()) {
        val nm = NotificationManagerCompat.from(context)
        val all = Store.daily.value
        val left = pending()
        if (all.isEmpty() || left.isEmpty() || !Notifier.canNotify(context)) {
            nm.cancel(NOTIFICATION_ID)
            return
        }
        val now = System.currentTimeMillis()
        fun line(p: Pending): String {
            val time = p.dueAt?.let { (if (it <= now) "⏰ " else "") + Fmt.time(context, it) }
            return "☐ ${p.item.title}" + (time?.let { " · $it" } ?: "")
        }
        val shown = left.take(MAX_LINES)
        val more = left.size - shown.size
        val title = "Today's list · ${left.size} of ${all.size} left"
        val text = if (dueTitles.isNotEmpty()) "Time now: ${dueTitles.joinToString(", ")}" else shown.joinToString(", ") { it.item.title }
        val style = NotificationCompat.InboxStyle().setBigContentTitle(title)
        shown.forEach { style.addLine(line(it)) }
        if (more > 0) style.setSummaryText("+$more more · tap to see all")

        val open = PendingIntent.getActivity(
            context, NOTIFICATION_ID, Nav.plansIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // One button per listed item (Android shows at most 3): opens that item's page.
        val actions = shown.map { p ->
            val pi = PendingIntent.getActivity(
                context, ITEM_REQUEST_BASE + p.item.id, Nav.dailyItemIntent(context, p.item.id),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            NotificationCompat.Action.Builder(0, p.item.title.take(20), pi).build()
        }
        val onDismiss = PendingIntent.getBroadcast(
            context, NOTIFICATION_ID,
            Intent(context, DismissReceiver::class.java).putExtra(AlarmReceiver.EXTRA_ID, NOTIFICATION_ID),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, Notifier.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(open)
            .setDeleteIntent(onDismiss)
            .setOnlyAlertOnce(!alert)
            .setSilent(!alert)
            .setShowWhen(false)
            .apply { actions.forEach { addAction(it) } }
            .build()
        n.flags = n.flags or android.app.Notification.FLAG_NO_CLEAR or android.app.Notification.FLAG_ONGOING_EVENT
        nm.notify(NOTIFICATION_ID, n)
    }

    /** One alarm: at the next cutoff or the next undone item's time, whichever comes first. */
    fun scheduleNext(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            context, ALARM_REQUEST, Intent(context, DailyAlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (Store.daily.value.isEmpty()) {
            am.cancel(pi)
            return
        }
        val now = System.currentTimeMillis()
        val nextItem = pending(now).mapNotNull { it.dueAt }.filter { it > now }.minOrNull()
        val next = listOfNotNull(DayClock.nextCutoff(now, Store.daySettings.value), nextItem).min()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)
        } else {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)
        }
    }
}

class DailyAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = DailyList.check(context, fromAlarm = true)
}
