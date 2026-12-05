package com.parzij.recurra.testing

import android.content.Context
import com.parzij.recurra.di.AppContainer
import java.util.UUID
import com.parzij.recurra.domain.model.*
import com.parzij.recurra.domain.repository.AuthRepository
import com.parzij.recurra.domain.repository.SubscriptionRepository
import com.parzij.recurra.domain.repository.UserRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import java.time.LocalDate

internal class UiTestRepositories(
    private val initialSubscriptions: List<Subscription> = sampleSubscriptions(LocalDate.now()),
    reminderContext: Context? = null,
) {
    val session = MutableStateFlow<AuthState>(AuthState.SignedOut)
    var pendingEmail: String? = null
    var profileGate: CompletableDeferred<Unit>? = null
    var writeGate: CompletableDeferred<Unit>? = null
    var writeError: RepositoryError? = null
    var createCalls = 0
        private set
    var logoutCalls = 0
        private set
    val edited = mutableListOf<Subscription>()
    val paused = mutableListOf<String>()
    val resumed = mutableListOf<String>()
    val deleted = mutableListOf<String>()
    private val users = mutableMapOf<String, User>()
    private val profiles = mutableMapOf<String, MutableStateFlow<User?>>()
    private val records = mutableMapOf<String, MutableStateFlow<List<Subscription>>>()

    fun signInAs(email: String, name: String = "") {
        users[email] = User(email, name.ifBlank { email.substringBefore('@') }, email)
        session.value = AuthState.SignedIn(email)
    }

    private fun uid() = (session.value as? AuthState.SignedIn)?.userId
        ?: throw RepositoryException(RepositoryError.UNAUTHENTICATED)

    private fun profile(uid: String) = profiles.getOrPut(uid) { MutableStateFlow(null) }

    fun subscriptions(uid: String) = records.getOrPut(uid) { MutableStateFlow(initialSubscriptions) }

    private val auth = object : AuthRepository {
        override suspend fun register(name: String, email: String, password: String): String {
            signInAs(email, name)
            return email
        }

        override suspend fun signIn(email: String, password: String): String {
            if (email !in users) signInAs(email) else session.value = AuthState.SignedIn(email)
            return email
        }

        override suspend fun completeRegistrationProfile(userId: String, name: String) {
            require(uid() == userId)
            users[userId] = users.getValue(userId).copy(name = name)
        }

        override suspend fun unverifiedEmail(userId: String, refresh: Boolean) = pendingEmail
        override suspend fun sendVerificationEmail(userId: String) = Unit

        override suspend fun signOut() {
            logoutCalls++
            session.value = AuthState.SignedOut
        }

        override suspend fun currentUserId() = (session.value as? AuthState.SignedIn)?.userId

        override fun observeAuthState() = session
    }

    private val userRepository = object : UserRepository {
        override suspend fun getProfile(): User? = profile(uid()).value

        override fun observeProfile() = flow { emitAll(profile(uid())) }

        override suspend fun ensureProfile(): User {
            val current = uid()
            profileGate?.await()
            return profile(current).value ?: users.getValue(current).also { profile(current).value = it }
        }
    }

    private val subscriptionRepository = object : SubscriptionRepository {
        override suspend fun getConfirmedSubscriptions(expectedUserId: String): List<Subscription> {
            check(uid() == expectedUserId)
            return subscriptions(expectedUserId).value
        }

        override fun observeSubscriptions(expectedUserId: String?) = flow {
            val current = uid()
            if (expectedUserId != null && current != expectedUserId) {
                throw RepositoryException(RepositoryError.SESSION_CHANGED)
            }
            emitAll(subscriptions(current))
        }

        override suspend fun getSubscription(id: String) = subscriptions(uid()).value.find { it.id == id }

        override suspend fun createSubscription(details: SubscriptionDetails): Subscription {
            val target = subscriptions(uid())
            val subscription = Subscription(
                "new-${++createCalls}", details.title, details.price, details.billingPeriod,
                details.firstPaymentDate, SubscriptionStatus.ACTIVE,
            )
            target.value += subscription
            writeGate?.await()
            writeError?.let {
                target.value = target.value.filterNot { it.id == subscription.id }
                throw RepositoryException(it)
            }
            return subscription
        }

        override suspend fun updateSubscription(id: String, details: SubscriptionDetails) {
            update(id) {
                it.copy(
                    title = details.title, price = details.price, billingPeriod = details.billingPeriod,
                    firstPaymentDate = details.firstPaymentDate,
                ).also(edited::add)
            }
        }

        override suspend fun deleteSubscription(id: String) {
            val target = subscriptions(uid())
            awaitWrite()
            deleted.add(id)
            target.value = target.value.filterNot { it.id == id }
        }

        override suspend fun updateStatus(id: String, status: SubscriptionStatus) {
            update(id) {
                (if (status == SubscriptionStatus.PAUSED) paused else resumed).add(id)
                it.copy(status = status)
            }
        }

        private suspend fun update(id: String, transform: (Subscription) -> Subscription) {
            val target = subscriptions(uid())
            awaitWrite()
            if (target.value.none { it.id == id }) throw RepositoryException(RepositoryError.NOT_FOUND)
            target.value = target.value.map { if (it.id == id) transform(it) else it }
        }
    }

    val container = AppContainer(
        authRepository = auth,
        userRepository = userRepository,
        subscriptionRepository = subscriptionRepository,
        reminderContext = reminderContext,
        scheduleReminderWork = false,
        reminderStorageName = "test-reminders-${UUID.randomUUID()}",
    )

    private suspend fun awaitWrite() {
        writeGate?.await()
        writeError?.let { throw RepositoryException(it) }
    }
}

internal fun sampleSubscriptions(month: LocalDate): List<Subscription> = listOf(
    Subscription("youtube", "YouTube Premium", 299, BillingPeriod.MONTH, month.withDayOfMonth(4), SubscriptionStatus.ACTIVE),
    Subscription("yandex", "Яндекс Плюс", 399, BillingPeriod.MONTH, month.withDayOfMonth(8), SubscriptionStatus.ACTIVE),
    Subscription("okko", "Okko", 799, BillingPeriod.MONTH, month.withDayOfMonth(15), SubscriptionStatus.ACTIVE),
    Subscription("spotify", "Spotify", 570, BillingPeriod.MONTH, month.withDayOfMonth(20), SubscriptionStatus.ACTIVE),
)
