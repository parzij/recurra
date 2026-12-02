package com.parzij.recurra.notification

import com.parzij.recurra.data.local.ReminderLedger
import com.parzij.recurra.data.local.ReminderSettings
import com.parzij.recurra.domain.model.RepositoryError
import com.parzij.recurra.domain.model.RepositoryException
import com.parzij.recurra.domain.model.SubscriptionReminder
import com.parzij.recurra.domain.repository.AuthRepository
import com.parzij.recurra.domain.repository.PendingSubscriptionWritesException
import com.parzij.recurra.domain.repository.SubscriptionRepository
import com.parzij.recurra.domain.usecase.notification.GetUpcomingRemindersUseCase
import java.time.LocalDate
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

internal interface ReminderPublisher {
    fun available(): Boolean
    fun reconcile(uid: String?, validTags: Set<String>? = null)
    fun cancelSubscription(uid: String, subscriptionId: String)
    fun publish(uid: String, reminder: SubscriptionReminder, alreadyDelivered: Boolean): Boolean
}

internal class ReminderCheck(
    private val auth: AuthRepository,
    private val subscriptions: SubscriptionRepository,
    private val readSettings: suspend (String) -> ReminderSettings,
    private val ledger: ReminderLedger,
    private val publisher: ReminderPublisher,
    private val upcoming: GetUpcomingRemindersUseCase,
    private val today: () -> LocalDate = LocalDate::now,
    private val readTimeoutMillis: Long = 12_000,
) {
    private val lock = Mutex()
    private var revision = 0L

    suspend fun synchronizeSession(onChanged: () -> Unit) = lock.withLock {
        val uid = auth.currentUserId()
        publisher.reconcile(uid)
        if (ledger.selectOwner(uid)) {
            revision++
            onChanged()
        }
    }

    suspend fun signOut(signOut: suspend () -> Unit, cancelWork: () -> Unit) = lock.withLock {
        signOut()
        revision++
        cancelWork()
        publisher.reconcile(null)
        ledger.selectOwner(null)
    }

    suspend fun invalidate(uid: String, subscriptionId: String, removeShown: Boolean) = lock.withLock {
        revision++
        ledger.invalidate(uid, subscriptionId)
        if (removeShown) publisher.cancelSubscription(uid, subscriptionId)
    }

    suspend fun schedule(uid: String, cancelOld: () -> Unit, start: () -> Unit) = lock.withLock {
        if (auth.currentUserId() != uid) return@withLock
        if (ledger.selectOwner(uid)) {
            revision++
            publisher.reconcile(uid)
            cancelOld()
        }
        if (readSettings(uid).enabled) start()
    }

    suspend fun updateSettings(
        uid: String,
        transform: (ReminderSettings) -> ReminderSettings,
        save: suspend (ReminderSettings) -> Unit,
        refreshWork: (Boolean) -> Unit,
    ) = lock.withLock {
        if (auth.currentUserId() != uid) return@withLock
        val updated = transform(readSettings(uid))
        save(updated)
        if (!updated.enabled) publisher.reconcile(uid, emptySet())
        refreshWork(updated.enabled)
    }

    suspend fun run(): Boolean {
        val uid = auth.currentUserId() ?: return false
        val startedAt = lock.withLock {
            if (!readSettings(uid).enabled || auth.currentUserId() != uid) return false
            if (ledger.selectOwner(uid)) {
                revision++
                publisher.reconcile(uid)
            }
            if (!publisher.available()) {
                publisher.reconcile(uid, emptySet())
                return false
            }
            revision
        }

        val confirmed = try {
            withTimeoutOrNull(readTimeoutMillis) { subscriptions.getConfirmedSubscriptions(uid) }
        } catch (_: PendingSubscriptionWritesException) {
            null
        } catch (error: RepositoryException) {
            when (error.reason) {
                RepositoryError.SESSION_CHANGED, RepositoryError.UNAUTHENTICATED -> return false
                RepositoryError.NETWORK_UNAVAILABLE -> null
                else -> return lock.withLock {
                    if (auth.currentUserId() == uid) {
                        if (error.reason == RepositoryError.PERMISSION_DENIED) ledger.clearCache(uid)
                        publisher.reconcile(uid, emptySet())
                    }
                    false
                }
            }
        }

        return lock.withLock {
            if (auth.currentUserId() != uid) return@withLock false
            if (revision != startedAt) return@withLock true
            val settings = readSettings(uid)
            if (!settings.enabled) return@withLock false
            if (confirmed != null) ledger.remember(uid, confirmed)
            val available = confirmed ?: ledger.cached(uid) ?: return@withLock true
            val date = today()
            ledger.prune(uid, date)
            val reminders = upcoming(available, date).filter { settings.allows(it.type) }
            publisher.reconcile(uid, reminders.mapTo(mutableSetOf()) { reminderTag(uid, it) })
            for (reminder in reminders) {
                val key = reminderTag(uid, reminder)
                val delivered = ledger.delivered(uid, key)
                if (auth.currentUserId() != uid || !publisher.available()) break
                if (publisher.publish(uid, reminder, delivered) && !delivered) {
                    ledger.markDelivered(uid, key, reminder.paymentDate)
                }
            }
            confirmed == null
        }
    }
}
