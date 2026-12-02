package com.parzij.recurra

import android.os.Bundle
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parzij.recurra.notification.ReminderDestination
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.parzij.recurra.ui.theme.RecurraTheme
import com.parzij.recurra.ui.theme.configureRecurraSystemBars
import com.parzij.recurra.ui.theme.keepComposeWindowInsets

class MainActivity : ComponentActivity() {
    private val container get() = (application as RecurraApplication).container

    private val reminder = MutableStateFlow<ReminderDestination?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        reminder.value = if (savedInstanceState == null) ReminderDestination.from(intent)
        else savedInstanceState.getString(ReminderDestination.UID)?.let { uid ->
            savedInstanceState.getString(ReminderDestination.SUBSCRIPTION)?.let { ReminderDestination(uid, it) }
        }
        window.configureRecurraSystemBars()
        setContent {
            val destination by reminder.collectAsStateWithLifecycle()
            RecurraTheme { RecurraApp(container, destination) { acknowledgeReminder(destination) } }
        }
        window.keepComposeWindowInsets()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        reminder.value = ReminderDestination.from(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        reminder.value?.let {
            outState.putString(ReminderDestination.UID, it.uid)
            outState.putString(ReminderDestination.SUBSCRIPTION, it.subscriptionId)
        }
    }

    private fun acknowledgeReminder(destination: ReminderDestination?) {
        reminder.compareAndSet(destination, null)
    }
}
