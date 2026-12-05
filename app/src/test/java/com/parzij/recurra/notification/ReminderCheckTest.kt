package com.parzij.recurra.notification

import com.parzij.recurra.data.local.ReminderLedger
import com.parzij.recurra.data.local.ReminderSettings
import com.parzij.recurra.domain.model.AuthState
import com.parzij.recurra.domain.model.BillingPeriod
import com.parzij.recurra.domain.model.RepositoryError
import com.parzij.recurra.domain.model.RepositoryException
import com.parzij.recurra.domain.model.Subscription
import com.parzij.recurra.domain.model.SubscriptionReminder
import com.parzij.recurra.domain.model.SubscriptionStatus
import com.parzij.recurra.domain.repository.PendingSubscriptionWritesException
import com.parzij.recurra.domain.repository.SubscriptionRepository
import com.parzij.recurra.domain.usecase.notification.GetUpcomingRemindersUseCase
import com.parzij.recurra.ui.FakeAuth
import com.parzij.recurra.ui.FakeSubscriptions
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class ReminderCheckTest {
    private val payment = LocalDate.of(2028, 12, 15)
    private var date = payment.minusDays(3)
    private val subscription = Subscription("service", "Music", 299, BillingPeriod.MONTH, payment, SubscriptionStatus.ACTIVE)
    private val auth = FakeAuth().apply { session.value = AuthState.SignedIn("owner") }
    private var settings = ReminderSettings(enabled = true)
    private var server: suspend () -> List<Subscription> = { listOf(subscription) }
    private val repository = object : SubscriptionRepository by FakeSubscriptions(auth) {
        override suspend fun getConfirmedSubscriptions(expectedUserId: String): List<Subscription> = server()
    }
    private val ledger = MemoryLedger()
    private val publisher = RecordingPublisher()
    private val check = ReminderCheck(auth, repository, { settings }, ledger, publisher, GetUpcomingRemindersUseCase(), { date }, 500)

    @Test
    fun simultaneousWorkersCannotPublishSameSlotTwice() = runTest {
        val first = async { check.run() }
        val second = async { check.run() }
        first.await()
        second.await()
        date = date.plusDays(1)
        check.run()
        assertEquals(listOf(3), publisher.posted.map { it.daysUntilPayment })
        date = date.plusDays(1)
        check.run()
        assertEquals(listOf(3, 1), publisher.posted.map { it.daysUntilPayment })
    }

    @Test
    fun disabledIntervalSettingsAndDeniedPermissionNeverRecordDelivery() = runTest {
        settings = ReminderSettings()
        check.run()
        settings = ReminderSettings(enabled = true, threeDays = false)
        check.run()
        settings = ReminderSettings(enabled = true)
        publisher.allowed = false
        check.run()
        assertTrue(ledger.history.isEmpty())
        publisher.allowed = true
        check.run()
        assertEquals(1, publisher.posted.size)
    }

    @Test
    fun fallsBackToConfirmedDataWithoutNetwork() = runTest {
        date = payment.minusDays(4)
        assertFalse(check.run())
        date = payment.minusDays(2)
        server = { throw RepositoryException(RepositoryError.NETWORK_UNAVAILABLE) }
        assertTrue(check.run())
        assertEquals(listOf(2), publisher.posted.map { it.daysUntilPayment })
    }

    @Test
    fun missingConfirmedDataAndTimeoutRetryWithoutPublishing() = runTest {
        server = { CompletableDeferred<List<Subscription>>().await() }
        assertTrue(check.run())
        assertNull(ledger.cached("owner"))
        assertTrue(publisher.posted.isEmpty())
    }

    @Test
    fun pendingMutationExcludesInvalidatedSubscriptionOnly() = runTest {
        date = payment.minusDays(4)
        server = { listOf(subscription, subscription.copy(id = "other")) }
        check.run()
        check.invalidate("owner", "service", removeShown = true)
        server = { throw PendingSubscriptionWritesException() }
        date = payment.minusDays(1)
        check.run()
        assertEquals(listOf("other"), publisher.posted.map { it.subscriptionId })
    }

    @Test
    fun uidChangeCannotUsePreviousCacheOrPublishOldInflightResponse() = runTest {
        val reading = CompletableDeferred<Unit>()
        val response = CompletableDeferred<List<Subscription>>()
        server = { reading.complete(Unit); response.await() }
        val old = async { check.run() }
        reading.await()
        auth.session.value = AuthState.SignedIn("different")
        check.synchronizeSession {}
        response.complete(listOf(subscription))
        assertFalse(old.await())
        assertTrue(publisher.posted.isEmpty())
        server = { throw RepositoryException(RepositoryError.NETWORK_UNAVAILABLE) }
        assertTrue(check.run())
        assertNull(ledger.cached("different"))
    }

    @Test
    fun logoutWhileReadIsPendingCancelsAndClearsPreviousNotifications() = runTest {
        check.run()
        val reading = CompletableDeferred<Unit>()
        val response = CompletableDeferred<List<Subscription>>()
        server = { reading.complete(Unit); response.await() }
        val worker = async { check.run() }
        reading.await()
        var cancelled = false
        check.signOut(auth::signOut) { cancelled = true }
        response.complete(listOf(subscription))
        assertFalse(worker.await())
        assertTrue(cancelled)
        assertNull(ledger.cached("owner"))
        assertTrue(publisher.active.isEmpty())
        assertEquals(1, publisher.posted.size)
    }

    @Test
    fun editsReconcileShownNotificationsAndDeniedReadsDoNotUseCache() = runTest {
        check.run()
        server = { listOf(subscription.copy(firstPaymentDate = payment.plusDays(4))) }
        check.run()
        assertTrue(publisher.active.isEmpty())
        date = date.plusDays(4)
        server = { throw RepositoryException(RepositoryError.PERMISSION_DENIED) }
        assertFalse(check.run())
        assertNull(ledger.cached("owner"))
        server = { throw RepositoryException(RepositoryError.NETWORK_UNAVAILABLE) }
        assertTrue(check.run())
        assertEquals(1, publisher.posted.size)
    }
}

private class MemoryLedger : ReminderLedger {
    private var owner: String? = null
    private var snapshot: List<Subscription>? = null
    val history = mutableSetOf<String>()

    override suspend fun selectOwner(uid: String?): Boolean {
        if (owner == uid) return false
        owner = uid
        snapshot = null
        return true
    }

    override suspend fun cached(uid: String) = snapshot.takeIf { uid == owner }

    override suspend fun clearCache(uid: String) {
        if (uid == owner) snapshot = null
    }

    override suspend fun remember(uid: String, subscriptions: List<Subscription>) {
        if (uid == owner) snapshot = subscriptions
    }

    override suspend fun invalidate(uid: String, subscriptionId: String) {
        if (uid == owner) snapshot = snapshot?.filterNot { it.id == subscriptionId }
    }

    override suspend fun delivered(uid: String, key: String) = key in history

    override suspend fun markDelivered(uid: String, key: String, paymentDate: LocalDate) {
        history.add(key)
    }

    override suspend fun prune(uid: String, today: LocalDate) = Unit
}

private class RecordingPublisher : ReminderPublisher {
    var allowed = true
    val posted = mutableListOf<SubscriptionReminder>()
    val active = mutableMapOf<String, SubscriptionReminder>()
    override fun available() = allowed

    override fun reconcile(uid: String?, validTags: Set<String>?) {
        if (uid == null) active.clear()
        if (validTags != null) active.keys.retainAll(validTags)
    }

    override fun cancelSubscription(uid: String, subscriptionId: String) {
        active.values.removeAll { it.subscriptionId == subscriptionId }
    }

    override fun publish(uid: String, reminder: SubscriptionReminder, alreadyDelivered: Boolean): Boolean {
        if (!allowed) return false
        if (!alreadyDelivered) {
            posted.add(reminder)
            active[reminderTag(uid, reminder)] = reminder
        }
        return true
    }
}
