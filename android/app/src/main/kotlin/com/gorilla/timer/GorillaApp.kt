package com.gorilla.timer

import android.app.Application
import com.gorilla.timer.data.Storage
import com.gorilla.timer.data.WeekStore
import com.gorilla.timer.timer.TimerController

class GorillaApp : Application() {
    lateinit var storage: Storage
        private set
    lateinit var weeks: WeekStore
        private set

    override fun onCreate() {
        super.onCreate()
        storage = Storage(this)
        weeks = WeekStore(this)
        TimerController.init(this, storage)
    }
}
