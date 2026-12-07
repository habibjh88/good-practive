package com.goodpractice.app.blocker

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.goodpractice.app.R
import com.goodpractice.app.data.Store
import com.goodpractice.app.ui.Fmt

/**
 * Sends the user home when a blocked app comes to the front during its schedule.
 * While a rule is locked it also closes the Settings pages that could switch this
 * protection off (this service, the uninstall shield, App info / uninstall of this app).
 */
class BlockerService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var lastBlockPkg: String? = null
    private var lastBlockAt = 0L
    private var lastGuardAt = 0L

    // A blocked app that is already open when the schedule starts fires no new event: re-check regularly.
    private val tick = object : Runnable {
        override fun run() {
            rootInActiveWindow?.packageName?.toString()?.let { checkApp(it) }
            handler.postDelayed(this, 15_000)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) checkApp(pkg)
        if (pkg in GUARDED_PACKAGES) guardSettings(pkg)
    }

    private fun checkApp(pkg: String) {
        if (pkg == packageName || pkg == "com.android.systemui") return
        val rule = Blocking.activeRuleFor(pkg) ?: return
        val now = SystemClock.elapsedRealtime()
        if (pkg == lastBlockPkg && now - lastBlockAt < 300) return
        lastBlockPkg = pkg
        lastBlockAt = now
        // Cover the app with the blocked screen; its OK / Back button goes home.
        // (A HOME action here would hide the blocked screen a moment after it opens.)
        startActivity(
            Intent(this, BlockedActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(BlockedActivity.EXTRA_PKG, pkg)
                .putExtra(BlockedActivity.EXTRA_UNTIL, Fmt.minutes(this, rule.endMin)),
        )
    }

    private fun guardSettings(pkg: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastGuardAt < 300) return
        lastGuardAt = now
        val lockUntil = Store.rules.value.filter { it.isLocked() }.maxOfOrNull { it.lockedUntil } ?: return
        val root = rootInActiveWindow ?: return
        val appName = getString(R.string.app_name)
        val adminMarker = getString(R.string.admin_label)
        val hit = root.has(SERVICE_MARKER) ||
            (root.has(adminMarker) && Blocking.isAdminActive(this)) ||
            (pkg in INSTALLER_PACKAGES && root.has(appName)) ||
            (root.has(appName) && APP_INFO_WORDS.any { root.has(it) })
        if (!hit) return
        performGlobalAction(GLOBAL_ACTION_BACK)
        performGlobalAction(GLOBAL_ACTION_HOME)
        Toast.makeText(this, "Locked until ${Fmt.dateTime(this, lockUntil)}", Toast.LENGTH_LONG).show()
    }

    private fun AccessibilityNodeInfo.has(text: String) = findAccessibilityNodeInfosByText(text).isNotEmpty()

    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        super.onDestroy()
    }

    companion object {
        /** Start of the service description (strings.xml); unique to this app's accessibility pages. */
        private const val SERVICE_MARKER = "Good Practice guard"
        private val INSTALLER_PACKAGES = setOf(
            "com.google.android.packageinstaller",
            "com.android.packageinstaller",
        )
        private val GUARDED_PACKAGES = INSTALLER_PACKAGES + setOf(
            "com.android.settings",
            "com.google.android.permissioncontroller",
            "com.miui.securitycenter",
        )
        /** Words on this app's App info page (English UI). */
        private val APP_INFO_WORDS = listOf("Force stop", "Uninstall", "Deactivate", "shortcut")
    }
}
