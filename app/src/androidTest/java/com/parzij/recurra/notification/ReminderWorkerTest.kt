package com.parzij.recurra.notification

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.parzij.recurra.data.local.ReminderSettings
import com.parzij.recurra.data.local.ReminderStore
import com.parzij.recurra.domain.model.SubscriptionReminder
import com.parzij.recurra.domain.usecase.notification.GetUpcomingRemindersUseCase
import com.parzij.recurra.testing.UiTestRepositories
import com.parzij.recurra.testing.sampleSubscriptions
import java.io.File
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ReminderWorkerTest {
    @Test
    fun executesRealWorkerWithInjectedDependenciesAndPersistsDelivery() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val today = LocalDate.of(2028, 12, 12)
        val fixture = UiTestRepositories(sampleSubscriptions(today))
        fixture.signInAs("worker@example.test")
        val dataScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val preferences = PreferenceDataStoreFactory.create(scope = dataScope) {
            File(context.cacheDir, "${UUID.randomUUID()}.preferences_pb")
        }
        val published = mutableListOf<SubscriptionReminder>()
        val sender = object : ReminderPublisher {
            override fun available() = true
            override fun reconcile(uid: String?, validTags: Set<String>?) = Unit
            override fun cancelSubscription(uid: String, subscriptionId: String) = Unit
            override fun publish(uid: String, reminder: SubscriptionReminder, alreadyDelivered: Boolean): Boolean {
                if (!alreadyDelivered) published.add(reminder)
                return !alreadyDelivered
            }
        }
        val check = ReminderCheck(
            fixture.container.authRepository,
            fixture.container.subscriptionRepository,
            { ReminderSettings(enabled = true) },
            ReminderStore(preferences),
            sender,
            GetUpcomingRemindersUseCase(),
            { today },
        )
        val factory = object : WorkerFactory() {
            override fun createWorker(
                appContext: Context, workerClassName: String, workerParameters: WorkerParameters,
            ) = SubscriptionReminderWorker(appContext, workerParameters, check)
        }
        try {
            repeat(2) {
                val worker = TestListenableWorkerBuilder<SubscriptionReminderWorker>(context)
                    .setWorkerFactory(factory).build()
                assertEquals(ListenableWorker.Result.success(), worker.doWork())
            }
            assertEquals(listOf("okko"), published.map { it.subscriptionId })
            assertEquals(799L, published.single().price)
        } finally {
            dataScope.cancel()
        }
    }
}
