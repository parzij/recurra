package com.parzij.recurra.testing

import android.app.Application
import android.content.Context
import androidx.test.runner.AndroidJUnitRunner
import com.parzij.recurra.RecurraApplication

class RecurraTestRunner : AndroidJUnitRunner() {
    override fun newApplication(loader: ClassLoader, name: String, context: Context): Application =
        super.newApplication(javaClass.classLoader ?: loader, TestRecurraApplication::class.java.name, context)
}

class TestRecurraApplication : RecurraApplication() {
    internal var fixture = UiTestRepositories()
    override val container get() = fixture.container
}
