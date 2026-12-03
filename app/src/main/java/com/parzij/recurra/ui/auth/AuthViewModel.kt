package com.parzij.recurra.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parzij.recurra.domain.model.AuthState
import com.parzij.recurra.domain.model.DomainValidationException
import com.parzij.recurra.domain.model.RegistrationProfileException
import com.parzij.recurra.domain.model.RepositoryError
import com.parzij.recurra.domain.model.RepositoryException
import com.parzij.recurra.domain.model.User
import com.parzij.recurra.domain.model.ValidationError
import com.parzij.recurra.domain.usecase.auth.AuthUseCases
import com.parzij.recurra.domain.usecase.auth.ProfileUseCases
import com.parzij.recurra.domain.usecase.subscription.SubscriptionUseCases
import com.parzij.recurra.ui.session.SessionSubscriptions
import com.parzij.recurra.ui.session.UiError
import com.parzij.recurra.ui.session.toUiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

data class AuthUiState(
    val session: AuthSessionUi = AuthSessionUi.Checking,
    val operation: AuthOperation? = null,
    val validationErrors: Set<ValidationError> = emptySet(),
    val error: UiError? = null,
    val verificationEmailSent: Boolean = false,
    val verificationStillPending: Boolean = false,
)

sealed interface AuthSessionUi {
    data object Checking : AuthSessionUi
    data object SignedOut : AuthSessionUi
    data class VerifyEmail(val userId: String, val email: String) : AuthSessionUi
    data class LoadingProfile(val userId: String) : AuthSessionUi
    data class NeedsProfile(val userId: String, val nameRequired: Boolean) : AuthSessionUi
    data class Ready(val user: User, val sessionId: Long) : AuthSessionUi
}

enum class AuthOperation { REGISTER, SIGN_IN, SIGN_OUT, RESTORE_PROFILE, VERIFY_EMAIL }

class AuthViewModel(
    private val auth: AuthUseCases,
    private val profiles: ProfileUseCases,
    subscriptions: SubscriptionUseCases,
) : ViewModel() {
    private val state = MutableStateFlow(AuthUiState())
    val uiState = state.asStateFlow()
    val sessionSubscriptions = SessionSubscriptions(viewModelScope, uiState, subscriptions, auth::currentUserId)

    private var observedAuth: AuthState = AuthState.Initializing
    private var authObserver: Job? = null
    private var profileJob: Job? = null
    private var sessionId = 0L
    private var recoveryName: Pair<String, String>? = null

    init {
        observeAuth()
    }

    fun signIn(email: String, password: String) =
        authenticate(AuthOperation.SIGN_IN) { auth.signIn(email, password) }

    fun register(name: String, email: String, password: String, confirmation: String, accepted: Boolean) =
        authenticate(AuthOperation.REGISTER, name) {
            auth.register(name, email, password, confirmation, accepted)
        }

    fun signOut() {
        if (state.value.operation != null || observedAuth !is AuthState.SignedIn) return
        state.value = state.value.copy(operation = AuthOperation.SIGN_OUT, error = null, validationErrors = emptySet())
        viewModelScope.launch {
            try {
                auth.signOut()
                if (auth.currentUserId() == null) onAuthChanged(AuthState.SignedOut)
            } catch (error: Exception) {
                state.value = state.value.copy(error = error.toUiError())
            } finally {
                state.value = state.value.copy(operation = null)
            }
        }
    }

    fun clearFormFeedback() {
        val current = state.value
        if (current.session == AuthSessionUi.SignedOut && current.operation == null) {
            state.value = current.copy(error = null, validationErrors = emptySet())
        }
    }

    fun retryStartup() {
        val current = state.value
        if (current.operation != null) return
        when (val session = current.session) {
            AuthSessionUi.Checking -> {
                authObserver?.cancel()
                state.value = AuthUiState()
                observeAuth()
            }
            is AuthSessionUi.LoadingProfile -> loadProfile(session.userId)
            else -> Unit
        }
    }

    fun retry() {
        if (state.value.operation != null) return
        if (authObserver?.isActive != true) {
            observeAuth()
            return
        }
        val authState = observedAuth as? AuthState.SignedIn ?: return
        val session = state.value.session
        if (session is AuthSessionUi.VerifyEmail) {
            checkEmailVerification()
            return
        }
        if (session is AuthSessionUi.NeedsProfile && session.nameRequired && recoveryName == null) return
        if (state.value.error != null || session is AuthSessionUi.NeedsProfile) loadProfile(authState.userId)
    }

    fun checkEmailVerification() {
        val pending = state.value.session as? AuthSessionUi.VerifyEmail ?: return
        if (state.value.operation == null) loadProfile(pending.userId, refreshVerification = true)
    }

    fun sendVerificationEmail() {
        val pending = state.value.session as? AuthSessionUi.VerifyEmail ?: return
        if (state.value.operation != null) return
        val generation = sessionId
        state.value = AuthUiState(pending, operation = AuthOperation.VERIFY_EMAIL)
        viewModelScope.launch {
            try {
                auth.sendVerificationEmail(pending.userId)
                if (sessionId == generation) state.value = AuthUiState(pending, verificationEmailSent = true)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (sessionId == generation) state.value = AuthUiState(pending, error = error.toUiError())
            }
        }
    }

    fun restoreProfile(name: String) {
        val session = state.value.session as? AuthSessionUi.NeedsProfile ?: return
        if (state.value.operation != null) return
        loadProfile(session.userId, name)
    }

    private fun authenticate(
        operation: AuthOperation,
        registrationName: String? = null,
        action: suspend () -> String,
    ) {
        if (state.value.operation != null || state.value.session != AuthSessionUi.SignedOut) return
        state.value = AuthUiState(AuthSessionUi.SignedOut, operation)
        viewModelScope.launch {
            try {
                val uid = action()
                state.value = state.value.copy(operation = null)
                val currentUid = auth.currentUserId()
                if (currentUid != null) {
                    onAuthChanged(AuthState.SignedIn(currentUid), load = false)
                    loadProfileIfPending(currentUid, sendVerification = operation == AuthOperation.REGISTER && uid == currentUid)
                } else if (observedAuth == AuthState.SignedIn(uid)) {
                    onAuthChanged(AuthState.SignedOut)
                }
            } catch (error: RegistrationProfileException) {
                state.value = state.value.copy(operation = null)
                if (auth.currentUserId() == error.userId) {
                    onAuthChanged(AuthState.SignedIn(error.userId), load = false)
                    recoveryName = registrationName?.let { error.userId to it }
                    state.value = AuthUiState(
                        AuthSessionUi.NeedsProfile(error.userId, nameRequired = true),
                        error = (error.cause ?: error).toUiError(),
                    )
                }
            } catch (error: DomainValidationException) {
                state.value = state.value.copy(operation = null, validationErrors = error.errors)
            } catch (error: Exception) {
                state.value = state.value.copy(operation = null, error = error.toUiError())
                (observedAuth as? AuthState.SignedIn)?.let { loadProfileIfPending(it.userId) }
            }
        }
    }

    private fun observeAuth() {
        authObserver = viewModelScope.launch {
            auth.observeAuthState().catch { error ->
                profileJob?.cancel()
                recoveryName = null
                observedAuth = AuthState.Initializing
                sessionId++
                state.value = AuthUiState(error = error.toUiError())
            }.collect { observed ->
                val isCurrent = when (observed) {
                    AuthState.Initializing -> true
                    AuthState.SignedOut -> auth.currentUserId() == null
                    is AuthState.SignedIn -> auth.currentUserId() == observed.userId
                }
                if (isCurrent) onAuthChanged(observed)
            }
        }
    }

    private fun onAuthChanged(authState: AuthState, load: Boolean = true) {
        if (observedAuth == authState) return
        observedAuth = authState
        profileJob?.cancel()
        recoveryName = null
        sessionId++
        val operation = state.value.operation
        state.value = when (authState) {
            AuthState.Initializing -> AuthUiState()
            AuthState.SignedOut -> AuthUiState(AuthSessionUi.SignedOut, operation)
            is AuthState.SignedIn -> AuthUiState(AuthSessionUi.LoadingProfile(authState.userId), operation)
        }
        if (load && authState is AuthState.SignedIn) loadProfileIfPending(authState.userId)
    }

    private fun loadProfileIfPending(uid: String, sendVerification: Boolean = false) {
        if (state.value.operation == null &&
            state.value.session == AuthSessionUi.LoadingProfile(uid) && profileJob?.isActive != true
        ) loadProfile(uid, sendVerification = sendVerification)
    }

    private fun loadProfile(
        uid: String,
        suppliedName: String? = recoveryName?.takeIf { it.first == uid }?.second,
        sendVerification: Boolean = false,
        refreshVerification: Boolean = false,
    ) {
        profileJob?.cancel()
        val generation = sessionId
        val pending = state.value.session as? AuthSessionUi.VerifyEmail
        val phase = state.value.readySessionFor(uid) ?: pending ?: AuthSessionUi.LoadingProfile(uid)
        val operation = when {
            refreshVerification -> AuthOperation.VERIFY_EMAIL
            suppliedName != null -> AuthOperation.RESTORE_PROFILE
            else -> null
        }
        state.value = AuthUiState(phase, operation)
        profileJob = viewModelScope.launch {
            var nameStillRequired = suppliedName != null
            try {
                val unverified = auth.unverifiedEmail(uid, refreshVerification)
                if (sessionId != generation || auth.currentUserId() != uid) return@launch
                if (unverified != null) {
                    if (suppliedName != null) {
                        auth.completeRegistrationProfile(uid, suppliedName)
                        if (sessionId != generation || auth.currentUserId() != uid) return@launch
                        recoveryName = null
                    }
                    state.value = AuthUiState(
                        AuthSessionUi.VerifyEmail(uid, unverified),
                        verificationStillPending = refreshVerification,
                    )
                    if (sendVerification || suppliedName != null) sendVerificationEmail()
                    return@launch
                }
                val existing = profiles.getProfile()
                if (sessionId != generation || auth.currentUserId() != uid) return@launch
                if (existing == null && suppliedName != null) {
                    auth.completeRegistrationProfile(uid, suppliedName)
                    recoveryName = null
                    nameStillRequired = false
                    if (sessionId != generation || auth.currentUserId() != uid) return@launch
                }
                val profile = existing ?: profiles.ensureProfile()
                if (sessionId != generation || auth.currentUserId() != uid) return@launch
                requireProfileOwner(profile, uid)
                recoveryName = null
                state.value = AuthUiState(AuthSessionUi.Ready(profile, generation))
                profiles.observeProfile().collect { updated ->
                    if (sessionId == generation && auth.currentUserId() == uid) {
                        if (updated != null) {
                            requireProfileOwner(updated, uid)
                            state.value = state.value.copy(session = AuthSessionUi.Ready(updated, generation))
                        } else {
                            state.value = AuthUiState(AuthSessionUi.NeedsProfile(uid, nameRequired = false))
                            profileJob?.cancel()
                        }
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: DomainValidationException) {
                if (sessionId == generation) state.value = AuthUiState(
                    AuthSessionUi.NeedsProfile(uid, nameRequired = true),
                    validationErrors = error.errors,
                )
            } catch (error: Exception) {
                val uiError = error.toUiError()
                if (sessionId == generation) {
                    val ready = state.value.session as? AuthSessionUi.Ready
                    val needsName = (error as? RepositoryException)?.reason == RepositoryError.PROFILE_IDENTITY_INCOMPLETE
                    val phase = ready ?: pending ?: AuthSessionUi.NeedsProfile(uid, nameRequired = needsName || nameStillRequired)
                    state.value = AuthUiState(phase, error = uiError)
                }
            }
        }
    }

    private fun AuthUiState.readySessionFor(uid: String): AuthSessionUi.Ready? =
        (session as? AuthSessionUi.Ready)?.takeIf { it.user.id == uid }

    private fun requireProfileOwner(profile: User, uid: String) {
        if (profile.id != uid || profile.name.isBlank() || profile.email.isBlank()) throw RepositoryException(RepositoryError.INVALID_DOCUMENT)
    }
}
