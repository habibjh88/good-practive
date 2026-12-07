package com.goodpractice.app.blocker

import android.app.admin.DevicePolicyManager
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

    fun adminComponent(context: Context) = ComponentName(context, AdminReceiver::class.java)

    fun isAdminActive(context: Context): Boolean =
        context.getSystemService(DevicePolicyManager::class.java).isAdminActive(adminComponent(context))

    fun removeAdmin(context: Context): Boolean {
        if (Store.anyLockActive()) return false
        context.getSystemService(DevicePolicyManager::class.java).removeActiveAdmin(adminComponent(context))
        return true
    }
}
