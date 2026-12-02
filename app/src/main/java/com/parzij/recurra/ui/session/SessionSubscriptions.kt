package com.parzij.recurra.ui.session

import com.parzij.recurra.domain.model.RepositoryError
import com.parzij.recurra.domain.model.RepositoryException
import com.parzij.recurra.domain.model.Subscription
import com.parzij.recurra.domain.model.User
import com.parzij.recurra.domain.usecase.subscription.SubscriptionUseCases
import com.parzij.recurra.ui.auth.AuthSessionUi
import com.parzij.recurra.ui.auth.AuthUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

data class SessionSubscriptionState(
    val sessionId: Long? = null,
    val subscriptions: List<Subscription>? = null,
    val error: UiError? = null,
)

internal data class SubscriptionScreenData(
    val user: User?,
    val subscriptions: List<Subscription>?,
    val loading: Boolean,
    val error: UiError?,
)

private data class ScreenSession(
    val ready: AuthSessionUi.Ready?,
    val preparing: Boolean,
    val error: UiError?,
)

@OptIn(ExperimentalCoroutinesApi::class)
class SessionSubscriptions internal constructor(
    scope: CoroutineScope,
    val authState: StateFlow<AuthUiState>,
    useCases: SubscriptionUseCases,
    private val currentUserId: suspend () -> String?,
) {
    private val retries = MutableStateFlow(0L)

    val state: StateFlow<SessionSubscriptionState> = combine(
        authState.map { it.readySession()?.let { ready -> ready.sessionId to ready.user.id } }.distinctUntilChanged(),
        retries,
    ) { owner, _ -> owner }
        .flatMapLatest { owner ->
            val sessionId = owner?.first
            flow {
                emit(SessionSubscriptionState(sessionId))
                if (owner != null) {
                    useCases.observeSubscriptions(expectedUserId = owner.second).collect {
                        emit(SessionSubscriptionState(sessionId, subscriptions = it))
                    }
                }
            }.catch { error -> emit(SessionSubscriptionState(sessionId, error = error.toUiError())) }
        }
        .stateIn(scope, SharingStarted.Eagerly, SessionSubscriptionState())

    internal val screenData: Flow<SubscriptionScreenData> = combine(
        authState.map { ScreenSession(it.readySession(), it.isPreparingSession(), it.error) }
            .distinctUntilChanged(),
        state,
    ) { session, data ->
        val snapshot = data.forSession(session.ready)
        SubscriptionScreenData(
            user = session.ready?.user,
            subscriptions = snapshot.subscriptions,
            loading = session.preparing ||
                (session.ready != null && snapshot.subscriptions == null && snapshot.error == null),
            error = snapshot.error ?: session.error,
        )
    }

    internal suspend fun requireCurrent(sessionId: Long?) {
        val uid = currentUserId()
        val owner = authState.value.readySession()
        if (owner == null || owner.sessionId != sessionId || owner.user.id != uid) {
            throw RepositoryException(RepositoryError.SESSION_CHANGED)
        }
    }

    fun retry() {
        val session = authState.value.session as? AuthSessionUi.Ready ?: return
        val snapshot = state.value
        if (snapshot.sessionId == session.sessionId && snapshot.error != null) retries.update { it + 1 }
    }
}

internal fun AuthUiState.readySession(): AuthSessionUi.Ready? = session as? AuthSessionUi.Ready

private fun AuthUiState.isPreparingSession(): Boolean =
    error == null && (session == AuthSessionUi.Checking || session is AuthSessionUi.LoadingProfile)

private fun SessionSubscriptionState.forSession(session: AuthSessionUi.Ready?): SessionSubscriptionState =
    if (session != null && sessionId == session.sessionId) this else SessionSubscriptionState()
