package com.goodpractice.app.blocker

import android.os.SystemClock
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import com.goodpractice.app.data.BlockRule
import com.goodpractice.app.data.Store
import java.util.Calendar

object Blocking {
    /** Rule that blocks [pkg] right now, if any. */
    fun activeRuleFor(pkg: String, cal: Calendar = Calendar.getInstance()): BlockRule? =
        Store.rules.value.firstOrNull { pkg in it.packages && it.isBlockingNow(cal) }

    fun isServiceEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        val me = ComponentName(context, BlockerService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    /** True when the service has done something in the last 60 s (it checks every 15 s). */
    fun isServiceAlive(): Boolean {
        val last = BlockerService.lastAlive
        return last > 0 && SystemClock.elapsedRealtime() - last < 60_000
    }
}
