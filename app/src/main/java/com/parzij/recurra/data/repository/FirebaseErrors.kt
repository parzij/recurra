package com.parzij.recurra.data.repository

import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.firestore.FirebaseFirestoreException
import com.parzij.recurra.domain.model.RepositoryError
import com.parzij.recurra.domain.model.RepositoryException
import kotlinx.coroutines.tasks.await

internal fun Exception.toDataException(): Exception {
    val reason = when (this) {
        is FirebaseNetworkException -> RepositoryError.NETWORK_UNAVAILABLE
        is FirebaseAuthUserCollisionException -> RepositoryError.ACCOUNT_ALREADY_EXISTS
        is FirebaseAuthInvalidCredentialsException,
        is FirebaseAuthInvalidUserException -> RepositoryError.INVALID_CREDENTIALS
        is FirebaseAuthException -> RepositoryError.SERVICE_FAILURE
        is FirebaseFirestoreException -> when (code) {
            FirebaseFirestoreException.Code.UNAUTHENTICATED -> RepositoryError.UNAUTHENTICATED
            FirebaseFirestoreException.Code.PERMISSION_DENIED -> RepositoryError.PERMISSION_DENIED
            FirebaseFirestoreException.Code.NOT_FOUND -> RepositoryError.NOT_FOUND
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> RepositoryError.NETWORK_UNAVAILABLE
            else -> RepositoryError.SERVICE_FAILURE
        }
        else -> return this
    }
    return RepositoryException(reason, cause = this)
}

internal suspend fun <T> Task<T>.awaitFirebase(): T =
    try {
        await()
    } catch (error: Exception) {
        throw error.toDataException()
    }
