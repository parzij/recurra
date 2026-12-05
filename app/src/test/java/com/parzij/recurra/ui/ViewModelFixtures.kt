package com.parzij.recurra.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parzij.recurra.domain.model.AuthState
import com.parzij.recurra.domain.model.BillingPeriod
import com.parzij.recurra.domain.model.RegistrationProfileException
import com.parzij.recurra.domain.model.RepositoryError
import com.parzij.recurra.domain.model.RepositoryException
import com.parzij.recurra.domain.model.Subscription
import com.parzij.recurra.domain.model.SubscriptionDetails
import com.parzij.recurra.domain.model.SubscriptionStatus
import com.parzij.recurra.domain.model.User
import com.parzij.recurra.domain.repository.AuthRepository
import com.parzij.recurra.domain.repository.SubscriptionRepository
import com.parzij.recurra.domain.repository.UserRepository
import com.parzij.recurra.domain.usecase.auth.AuthUseCases
import com.parzij.recurra.domain.usecase.auth.ProfileUseCases
import com.parzij.recurra.domain.usecase.subscription.SubscriptionUseCases
import com.parzij.recurra.ui.auth.AuthViewModel
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

internal val january = LocalDate.of(2028, 1, 31)

internal fun subscription(
    id: String = "sub",
    price: Long = 1200,
    period: BillingPeriod = BillingPeriod.YEAR,
    status: SubscriptionStatus = SubscriptionStatus.ACTIVE,
) = Subscription(id, id, price, period, january, status)

internal class ViewModelFixture {
    val auth = FakeAuth()
    val profiles = FakeProfiles(auth)
    val subscriptions = FakeSubscriptions(auth)
    val subscriptionUseCases = SubscriptionUseCases(subscriptions)
    private val models = mutableListOf<ViewModel>()

    val root = track(AuthViewModel(AuthUseCases(auth), ProfileUseCases(profiles), subscriptionUseCases))
    val session get() = root.sessionSubscriptions

    fun signIn(uid: String, name: String = uid) {
        profiles.profile(uid).value = User(uid, name, "$uid@example.test")
        auth.session.value = AuthState.SignedIn(uid)
    }

    fun <T : ViewModel> track(viewModel: T): T = viewModel.also { models.add(it) }

    fun close() {
        models.forEach { it.viewModelScope.cancel() }
    }
}

internal class FakeAuth : AuthRepository {
    val session = MutableStateFlow<AuthState>(AuthState.Initializing)
    val names = mutableMapOf<String, String>()
    var signInFailure: RepositoryError? = null
    var registrationFailure: RepositoryError? = null
    var partialRegistration = false
    var registerCount = 0
    var recoveryCount = 0
    var signInCount = 0
    var signInGate: CompletableDeferred<Unit>? = null

    override fun observeAuthState() = session
    override suspend fun currentUserId() = (session.value as? AuthState.SignedIn)?.userId

    override suspend fun register(name: String, email: String, password: String): String {
        registerCount++
        registrationFailure?.let { throw RepositoryException(it) }
        session.value = AuthState.SignedIn("registered")
        if (partialRegistration) {
            throw RegistrationProfileException("registered", RepositoryException(RepositoryError.NETWORK_UNAVAILABLE))
        }
        names["registered"] = name
        return "registered"
    }

    override suspend fun signIn(email: String, password: String): String {
        signInCount++
        signInGate?.await()
        signInFailure?.let { throw RepositoryException(it) }
        session.value = AuthState.SignedIn("signed-in")
        return "signed-in"
    }

    override suspend fun completeRegistrationProfile(userId: String, name: String) {
        check(currentUserId() == userId)
        recoveryCount++
        names.putIfAbsent(userId, name)
    }

    var pendingEmail: String? = null
    var verificationEmails = 0
    override suspend fun unverifiedEmail(userId: String, refresh: Boolean) = pendingEmail
    override suspend fun sendVerificationEmail(userId: String) { verificationEmails++ }

    override suspend fun signOut() {
        session.value = AuthState.SignedOut
    }
}

internal class FakeProfiles(private val auth: FakeAuth) : UserRepository {
    private val profiles = mutableMapOf<String, MutableStateFlow<User?>>()
    var ensureCount = 0
    var failure: RepositoryError? = null
    var readGate: CompletableDeferred<Unit>? = null

    fun profile(uid: String) = profiles.getOrPut(uid) { MutableStateFlow(null) }

    override suspend fun getProfile(): User? {
        val uid = checkNotNull(auth.currentUserId())
        readGate?.await()
        return profile(uid).value
    }

    override fun observeProfile() = flow {
        emitAll(profile(checkNotNull(auth.currentUserId())))
    }

    override suspend fun ensureProfile(): User {
        ensureCount++
        failure?.let { throw RepositoryException(it) }
        val uid = checkNotNull(auth.currentUserId())
        val name = auth.names[uid] ?: throw RepositoryException(RepositoryError.PROFILE_IDENTITY_INCOMPLETE)
        return profile(uid).value ?: User(uid, name, "$uid@example.test").also { profile(uid).value = it }
    }
}

internal class FakeSubscriptions(private val auth: FakeAuth) : SubscriptionRepository {
    private val sources = mutableMapOf<String, MutableStateFlow<List<Subscription>>>()
    var starts = 0
    var stops = 0
    var creates = 0
    var writes = 0
    var readFailure: RepositoryError? = null
    var writeFailure: RepositoryError? = null
    var writeGate: CompletableDeferred<Unit>? = null

    fun snapshot(uid: String) = sources.getOrPut(uid) { MutableStateFlow(emptyList()) }

    override fun observeSubscriptions(expectedUserId: String?) = flow {
        starts++
        try {
            readFailure?.let { throw RepositoryException(it) }
            val uid = checkNotNull(auth.currentUserId())
            check(expectedUserId == uid)
            emitAll(snapshot(uid))
        } finally {
            stops++
        }
    }

    override suspend fun getSubscription(id: String): Subscription? =
        current().value.firstOrNull { it.id == id }

    override suspend fun createSubscription(details: SubscriptionDetails): Subscription {
        creates++
        val source = current()
        val saved = subscription(id = "generated").withDetails(details)
        source.value += saved
        writeGate?.await()
        writeFailure?.let {
            source.value = source.value.filterNot { sub -> sub.id == saved.id }
            throw RepositoryException(it)
        }
        return saved
    }

    override suspend fun updateSubscription(id: String, details: SubscriptionDetails) =
        update(id) { it.withDetails(details) }

    override suspend fun updateStatus(id: String, status: SubscriptionStatus) =
        update(id) { it.copy(status = status) }

    override suspend fun deleteSubscription(id: String) {
        val source = current()
        recordWrite()
        source.value = source.value.filterNot { it.id == id }
    }

    private suspend fun update(id: String, transform: (Subscription) -> Subscription) {
        val source = current()
        recordWrite()
        if (source.value.none { it.id == id }) throw RepositoryException(RepositoryError.NOT_FOUND)
        source.value = source.value.map { if (it.id == id) transform(it) else it }
    }

    private suspend fun recordWrite() {
        writes++
        writeGate?.await()
        writeFailure?.let { throw RepositoryException(it) }
    }

    private suspend fun current() = snapshot(checkNotNull(auth.currentUserId()))

    private fun Subscription.withDetails(details: SubscriptionDetails) = copy(
        title = details.title,
        price = details.price,
        billingPeriod = details.billingPeriod,
        firstPaymentDate = details.firstPaymentDate,
    )
}
