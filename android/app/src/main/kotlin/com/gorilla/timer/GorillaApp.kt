package com.gorilla.timer

import android.app.Application
import com.gorilla.timer.data.Storage
import com.gorilla.timer.timer.TimerController

class GorillaApp : Application() {
    lateinit var storage: Storage
        private set

    override fun onCreate() {
        super.onCreate()
        storage = Storage(this)
        TimerController.init(this, storage)
    }
}
