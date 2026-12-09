package com.goodpractice.app.ui

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow

/** Small in-app navigation: which daily item page to show (from the notification or the list). */
object Nav {
    private const val EXTRA_DAILY_ITEM = "open_daily_item"
    private const val EXTRA_PLANS = "open_plans"

    val openDailyItem = MutableStateFlow<Int?>(null)
    val openPlansTab = MutableStateFlow(false)

    fun dailyItemIntent(context: Context, id: Int): Intent =
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_DAILY_ITEM, id)

    fun plansIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_PLANS, true)

    fun handle(intent: Intent?) {
        intent ?: return
        val id = intent.getIntExtra(EXTRA_DAILY_ITEM, -1)
        if (id > 0) {
            openPlansTab.value = true
            openDailyItem.value = id
        } else if (intent.getBooleanExtra(EXTRA_PLANS, false)) {
            openPlansTab.value = true
        }
    }
}
