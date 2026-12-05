package com.parzij.recurra.ui

import com.parzij.recurra.domain.model.AuthState
import com.parzij.recurra.domain.model.RepositoryError
import com.parzij.recurra.domain.model.User
import com.parzij.recurra.domain.model.ValidationError
import com.parzij.recurra.ui.auth.AuthOperation
import com.parzij.recurra.ui.auth.AuthSessionUi
import com.parzij.recurra.ui.session.UiError
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {
    private lateinit var fixture: ViewModelFixture

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        fixture = ViewModelFixture()
    }

    @After
    fun tearDown() {
        fixture.close()
        Dispatchers.resetMain()
    }

    @Test
    fun registrationKeepsProfileLockedUntilEmailIsVerified() = runTest {
        val root = fixture.root
        fixture.auth.session.value = AuthState.SignedOut
        val email = "dana@example.com"
        fixture.auth.pendingEmail = email
        runCurrent()

        root.register("Dana", email, "password", "password", true)
        runCurrent()
        assertEquals(AuthSessionUi.VerifyEmail("registered", email), root.uiState.value.session)
        assertEquals(1, fixture.auth.verificationEmails)
        assertEquals(0, fixture.profiles.ensureCount)

        root.checkEmailVerification()
        runCurrent()
        assertEquals(true, root.uiState.value.verificationStillPending)
        assertEquals(0, fixture.profiles.ensureCount)

        root.sendVerificationEmail()
        runCurrent()
        assertEquals(2, fixture.auth.verificationEmails)

        fixture.auth.pendingEmail = null
        root.checkEmailVerification()
        runCurrent()
        assertEquals("registered", (root.uiState.value.session as AuthSessionUi.Ready).user.id)
        assertEquals(1, fixture.profiles.ensureCount)
    }

    @Test
    fun startsCheckingAndRestoresExistingProfileWithoutCreatingIt() = runTest {
        val root = fixture.root
        runCurrent()
        assertEquals(AuthSessionUi.Checking, root.uiState.value.session)
        fixture.signIn("existing", "Dana")
        runCurrent()
        assertEquals("Dana", (root.uiState.value.session as AuthSessionUi.Ready).user.name)
        assertEquals(0, fixture.profiles.ensureCount)
    }

    @Test
    fun successfulSignInWaitsForProfileAndDoesNotSubmitTwice() = runTest {
        val root = fixture.root
        fixture.auth.session.value = AuthState.SignedOut
        val signInGate = CompletableDeferred<Unit>()
        val profileGate = CompletableDeferred<Unit>()
        fixture.auth.signInGate = signInGate
        fixture.profiles.readGate = profileGate
        fixture.profiles.profile("signed-in").value = User("signed-in", "Dana", "dana@example.com")
        runCurrent()

        root.signIn("dana@example.com", "password")
        root.signIn("dana@example.com", "password")
        runCurrent()
        assertEquals(AuthOperation.SIGN_IN, root.uiState.value.operation)
        assertEquals(1, fixture.auth.signInCount)
        signInGate.complete(Unit)
        runCurrent()
        assertEquals(AuthSessionUi.LoadingProfile("signed-in"), root.uiState.value.session)
        profileGate.complete(Unit)
        runCurrent()
        assertEquals("signed-in", (root.uiState.value.session as AuthSessionUi.Ready).user.id)
    }

    @Test
    fun exposesCredentialAndRegistrationErrors() = runTest {
        fixture.auth.session.value = AuthState.SignedOut
        fixture.auth.signInFailure = RepositoryError.INVALID_CREDENTIALS
        fixture.auth.registrationFailure = RepositoryError.ACCOUNT_ALREADY_EXISTS
        runCurrent()
        val root = fixture.root
        root.signIn("dana@example.com", "password")
        runCurrent()
        assertEquals(UiError.Repository(RepositoryError.INVALID_CREDENTIALS), root.uiState.value.error)
        root.register("", "", "bad", "bad", false)
        runCurrent()
        assertEquals(0, fixture.auth.registerCount)
        assertEquals(true, ValidationError.NAME_REQUIRED in root.uiState.value.validationErrors)
        root.register("Dana", "dana@example.com", "password", "password", true)
        runCurrent()
        assertEquals(UiError.Repository(RepositoryError.ACCOUNT_ALREADY_EXISTS), root.uiState.value.error)
        assertEquals(AuthSessionUi.SignedOut, root.uiState.value.session)
    }

    @Test
    fun partialRegistrationRetriesDisplayNameWithoutCreatingAnotherAccount() = runTest {
        fixture.auth.session.value = AuthState.SignedOut
        fixture.auth.partialRegistration = true
        runCurrent()
        val root = fixture.root
        root.register("Dana", "dana@example.com", "password", "password", true)
        runCurrent()
        assertEquals(AuthSessionUi.NeedsProfile("registered", true), root.uiState.value.session)
        assertEquals(0, fixture.profiles.ensureCount)
        root.retry()
        runCurrent()
        assertEquals("Dana", (root.uiState.value.session as AuthSessionUi.Ready).user.name)
        assertEquals(1, fixture.auth.registerCount)
        assertEquals(1, fixture.auth.recoveryCount)
    }

    @Test
    fun restartWithIncompleteIdentityAsksForRealNameAndRecovers() = runTest {
        fixture.auth.session.value = AuthState.SignedIn("partial")
        runCurrent()
        val root = fixture.root
        assertEquals(AuthSessionUi.NeedsProfile("partial", true), root.uiState.value.session)
        root.restoreProfile(" ")
        runCurrent()
        assertEquals(setOf(ValidationError.NAME_REQUIRED), root.uiState.value.validationErrors)
        root.restoreProfile("  Dana  ")
        runCurrent()
        assertEquals("Dana", (root.uiState.value.session as AuthSessionUi.Ready).user.name)
        assertEquals(0, fixture.auth.registerCount)
    }

    @Test
    fun failedProfileCreationRetriesWithoutRegistrationAndLogoutClearsSession() = runTest {
        fixture.auth.session.value = AuthState.SignedOut
        fixture.profiles.failure = RepositoryError.NETWORK_UNAVAILABLE
        runCurrent()
        val root = fixture.root
        root.register("Dana", "dana@example.com", "password", "password", true)
        runCurrent()
        assertEquals(AuthSessionUi.NeedsProfile("registered", false), root.uiState.value.session)
        assertEquals(UiError.Repository(RepositoryError.NETWORK_UNAVAILABLE), root.uiState.value.error)
        fixture.profiles.failure = null
        root.retry()
        runCurrent()
        assertEquals("registered", (root.uiState.value.session as AuthSessionUi.Ready).user.id)
        assertEquals(1, fixture.auth.registerCount)
        root.signOut()
        runCurrent()
        assertEquals(AuthSessionUi.SignedOut, root.uiState.value.session)
        assertNull(root.uiState.value.error)
        assertNull(fixture.session.state.value.subscriptions)
    }
}
