package com.goodpractice.app.reminders

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.goodpractice.app.R
import com.goodpractice.app.data.Plan
import com.goodpractice.app.data.Repeat
import com.goodpractice.app.ui.Fmt
import com.goodpractice.app.ui.MainActivity

object Notifier {
    const val CHANNEL_REMINDERS = "plan_reminders"

    fun createChannels(context: Context) {
        val sound = Uri.parse("android.resource://${context.packageName}/${R.raw.chime}")
        val attrs = AudioAttributes.Builder()
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .build()
        val channel = NotificationChannel(CHANNEL_REMINDERS, "Plan reminders", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Sticky reminders for your plans"
            setSound(sound, attrs)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 250, 200, 250)
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    @SuppressLint("MissingPermission") // checked in canNotify()
    fun show(context: Context, plan: Plan, silent: Boolean) {
        if (!canNotify(context)) return
        val firedAt = if (plan.lastFiredAt > 0) plan.lastFiredAt else plan.remindAt
        val lines = buildList {
            add("Time: ${Fmt.dateTime(context, firedAt)}")
            plan.endAt?.let { add("Ends: ${Fmt.dateTime(context, it)}") }
            if (plan.repeat == Repeat.DAILY) add("Repeats daily")
            if (plan.note.isNotBlank()) add(plan.note)
            add("Open the plan list to stop this alert.")
        }
        val open = PendingIntent.getActivity(
            context, plan.id,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // Android 14+ lets users swipe away "ongoing" notifications; we re-post it from DismissReceiver.
        val onDismiss = PendingIntent.getBroadcast(
            context, plan.id,
            Intent(context, DismissReceiver::class.java).putExtra(AlarmReceiver.EXTRA_ID, plan.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle(plan.title)
            .setContentText(lines.first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(open)
            .setDeleteIntent(onDismiss)
            .setOnlyAlertOnce(silent)
            .setSilent(silent)
            .setWhen(firedAt)
            .setShowWhen(true)
            .build()
        n.flags = n.flags or android.app.Notification.FLAG_NO_CLEAR or android.app.Notification.FLAG_ONGOING_EVENT
        NotificationManagerCompat.from(context).notify(plan.id, n)
    }

    fun cancel(context: Context, id: Int) = NotificationManagerCompat.from(context).cancel(id)

    fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
}
