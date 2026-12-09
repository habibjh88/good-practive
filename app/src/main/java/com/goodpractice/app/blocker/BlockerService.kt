package com.goodpractice.app.blocker

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import com.goodpractice.app.ui.Fmt

/** Covers a blocked app with the "blocked" screen when it comes to the front during its schedule. */
class BlockerService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var lastBlockPkg: String? = null
    private var lastBlockAt = 0L

    // A blocked app that is already open when the schedule starts fires no new event: re-check regularly.
    private val tick = object : Runnable {
        override fun run() {
            lastAlive = SystemClock.elapsedRealtime()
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
        lastAlive = SystemClock.elapsedRealtime()
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) checkApp(pkg)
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

    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        lastAlive = 0L
        super.onDestroy()
    }

    companion object {
        /** Last time the service did anything (elapsedRealtime); 0 = not running in this process. */
        @Volatile
        var lastAlive = 0L
    }
}
