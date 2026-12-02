package com.parzij.recurra

import android.app.Application
import com.parzij.recurra.di.AppContainer

open class RecurraApplication : Application() {
    open val container by lazy { AppContainer(reminderContext = this) }

    override fun onCreate() {
        super.onCreate()
        container.reminders?.start()
    }
}
