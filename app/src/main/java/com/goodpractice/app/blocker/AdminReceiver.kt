package com.goodpractice.app.blocker

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

/** Active device admin = Android refuses to uninstall the app until it is deactivated. */
class AdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        "Your blocking schedule will stop protecting you."
}
