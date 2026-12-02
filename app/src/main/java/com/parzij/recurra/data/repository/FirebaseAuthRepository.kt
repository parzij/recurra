package com.parzij.recurra.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import com.parzij.recurra.domain.model.AuthState
import com.parzij.recurra.domain.model.RegistrationProfileException
import com.parzij.recurra.domain.model.RepositoryError
import com.parzij.recurra.domain.model.RepositoryException
import com.parzij.recurra.domain.repository.AuthRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow

class FirebaseAuthRepository(private val auth: FirebaseAuth) : AuthRepository {
    override suspend fun register(name: String, email: String, password: String): String {
        val user = auth.createUserWithEmailAndPassword(email, password).awaitFirebase().user
            ?: throw RepositoryException(RepositoryError.SERVICE_FAILURE)
        try {
            saveDisplayName(user, name)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            throw RegistrationProfileException(user.uid, error)
        }
        return user.uid
    }

    override suspend fun signIn(email: String, password: String): String =
        auth.signInWithEmailAndPassword(email, password).awaitFirebase().user?.uid
            ?: throw RepositoryException(RepositoryError.SERVICE_FAILURE)

    override suspend fun unverifiedEmail(userId: String, refresh: Boolean): String? {
        auth.requireSameUser(userId)
        if (refresh) auth.requireUser().reload().awaitFirebase()
        auth.requireSameUser(userId)
        val user = auth.requireUser()
        if (!user.isEmailVerified) {
            return user.email ?: throw RepositoryException(RepositoryError.INVALID_DOCUMENT)
        }
        if (refresh) {
            user.getIdToken(true).awaitFirebase()
            auth.requireSameUser(userId)
        }
        return null
    }

    override suspend fun sendVerificationEmail(userId: String) {
        auth.requireSameUser(userId)
        auth.requireUser().sendEmailVerification().awaitFirebase()
        auth.requireSameUser(userId)
    }

    override suspend fun signOut() = auth.signOut()

    override suspend fun currentUserId(): String? = auth.currentUser?.uid

    override fun observeAuthState(): Flow<AuthState> = auth.authStates()

    override suspend fun completeRegistrationProfile(userId: String, name: String) {
        val user = auth.requireUser()
        auth.requireSameUser(userId)
        if (user.displayName.isNullOrBlank()) saveDisplayName(user, name)
    }

    private suspend fun saveDisplayName(user: FirebaseUser, name: String) {
        auth.requireSameUser(user.uid)
        user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name).build()).awaitFirebase()
        auth.requireSameUser(user.uid)
    }
}
