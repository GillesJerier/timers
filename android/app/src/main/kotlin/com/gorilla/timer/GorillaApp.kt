package com.gorilla.timer

import android.app.Application
import com.gorilla.timer.data.Backups
import com.gorilla.timer.data.HealthConnect
import com.gorilla.timer.data.Storage
import com.gorilla.timer.data.TrainingLog
import com.gorilla.timer.data.WeekStore
import com.gorilla.timer.timer.TimerController

class GorillaApp : Application() {
    lateinit var storage: Storage
        private set
    lateinit var weeks: WeekStore
        private set
    lateinit var log: TrainingLog
        private set
    lateinit var backups: Backups
        private set
    val health by lazy { HealthConnect(this) }

    override fun onCreate() {
        super.onCreate()
        storage = Storage(this)
        weeks = WeekStore(this)
        log = TrainingLog(this)
        backups = Backups(this, storage, weeks, log)
        TimerController.init(this, storage)
        TimerController.onSaved = { workout, times ->
            if (workout.section != null) log.afterBlock(workout.section!!, times) { backups.auto() }
        }
    }
}
