package com.parzij.recurra.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.parzij.recurra.domain.model.AuthState
import com.parzij.recurra.domain.model.RepositoryError
import com.parzij.recurra.domain.model.RepositoryException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transform

internal fun FirebaseAuth.requireUser(): FirebaseUser =
    currentUser ?: throw RepositoryException(RepositoryError.UNAUTHENTICATED)

internal fun FirebaseAuth.requireSameUser(uid: String) {
    if (currentUser?.uid != uid) throw RepositoryException(RepositoryError.SESSION_CHANGED)
}

internal fun FirebaseAuth.authStates(): Flow<AuthState> = callbackFlow {
    send(AuthState.Initializing)
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser?.let { AuthState.SignedIn(it.uid) } ?: AuthState.SignedOut)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}.buffer(Channel.UNLIMITED).distinctUntilChanged()

@OptIn(ExperimentalCoroutinesApi::class)
internal fun <T> FirebaseAuth.observeInSession(
    expectedUserId: String? = null,
    observe: (String) -> Flow<T>,
): Flow<T> =
    authStates().flatMapLatest { state ->
        when (state) {
            AuthState.Initializing -> emptyFlow()
            AuthState.SignedOut -> flow {
                throw RepositoryException(RepositoryError.UNAUTHENTICATED)
            }
            is AuthState.SignedIn -> if (expectedUserId == null || state.userId == expectedUserId) {
                observe(state.userId).map { value -> state.userId to value }
            } else {
                flow { throw RepositoryException(RepositoryError.SESSION_CHANGED) }
            }
        }
    }.buffer(0).transform { (uid, value) ->
        if (currentUser?.uid == uid) emit(value)
    }

internal fun <S : Any, T> FirebaseAuth.snapshotFlow(
    uid: String,
    listen: ((S?, FirebaseFirestoreException?) -> Unit) -> ListenerRegistration,
    accept: (S) -> Boolean,
    map: (S) -> T,
): Flow<T> = callbackFlow {
    val registration = listen { snapshot, error ->
        if (currentUser?.uid != uid) return@listen
        when {
            error != null -> close(error.toDataException())
            snapshot == null -> close(RepositoryException(RepositoryError.SERVICE_FAILURE))
            accept(snapshot) -> try {
                trySend(map(snapshot))
            } catch (failure: RepositoryException) {
                close(failure)
            }
        }
    }
    awaitClose { registration.remove() }
}.buffer(Channel.CONFLATED)
