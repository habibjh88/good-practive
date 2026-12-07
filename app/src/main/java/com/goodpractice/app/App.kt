package com.goodpractice.app

import android.app.Application
import com.goodpractice.app.data.Store
import com.goodpractice.app.reminders.Notifier

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Notifier.createChannels(this)
    }
}
