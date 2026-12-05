package com.parzij.recurra.notification

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.parzij.recurra.data.local.NotificationSettingsStore
import com.parzij.recurra.data.local.ReminderSettings
import com.parzij.recurra.data.local.ReminderStore
import com.parzij.recurra.domain.model.AuthState
import com.parzij.recurra.domain.repository.AuthRepository
import com.parzij.recurra.domain.repository.SubscriptionRepository
import com.parzij.recurra.domain.usecase.notification.GetUpcomingRemindersUseCase
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ReminderRuntime internal constructor(
    context: Context,
    private val auth: AuthRepository,
    subscriptions: SubscriptionRepository,
    upcoming: GetUpcomingRemindersUseCase,
    private val scheduleBackgroundWork: Boolean,
    storageName: String,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val file = File(context.noBackupFilesDir, "$storageName.preferences_pb")
    private val preferences = PreferenceDataStoreFactory.create(produceFile = { file })
    private val helper = NotificationHelper(context)
    private val scheduler = ReminderScheduler(context)
    internal val settings = NotificationSettingsStore(preferences)
    internal val check = ReminderCheck(auth, subscriptions, settings::read, ReminderStore(preferences), helper, upcoming)
    private var started = false

    internal fun start() {
        if (started) return
        started = true
        helper.createChannel()
        scope.launch {
            auth.observeAuthState().collect { state ->
                if (state != AuthState.Initializing) {
                    ignoreStorageFailure { check.synchronizeSession(::cancelWork) }
                }
            }
        }
    }

    internal fun available() = helper.available()

    internal suspend fun update(uid: String, transform: (ReminderSettings) -> ReminderSettings) {
        check.updateSettings(uid, transform, { settings.update(uid, it) }) { enabled ->
            if (enabled) requestWork(urgent = true) else cancelWork()
        }
    }

    internal fun ready(uid: String) {
        scope.launch {
            ignoreStorageFailure { check.schedule(uid, ::cancelWork) { requestWork() } }
        }
    }

    internal fun subscriptionConfirmed(uid: String) {
        scope.launch {
            ignoreStorageFailure { check.schedule(uid, ::cancelWork) { requestWork(urgent = true) } }
        }
    }

    internal suspend fun signOut(action: suspend () -> Unit) = check.signOut(action, ::cancelWork)

    private fun requestWork(urgent: Boolean = false) {
        if (scheduleBackgroundWork) {
            scheduler.startPeriodic()
            scheduler.requestCheck(urgent)
        }
    }

    private fun cancelWork() {
        if (scheduleBackgroundWork) scheduler.cancel()
    }

    private suspend fun ignoreStorageFailure(action: suspend () -> Unit) {
        try {
            action()
        } catch (_: IOException) {
            // Scheduling can continue when the reminder state is unavailable.
        }
    }
}
