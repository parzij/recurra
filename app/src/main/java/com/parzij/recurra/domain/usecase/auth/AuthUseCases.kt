package com.parzij.recurra.domain.usecase.auth

import com.parzij.recurra.domain.model.valueOrThrow
import com.parzij.recurra.domain.repository.AuthRepository

class AuthUseCases(private val repository: AuthRepository) {
    suspend fun register(
        name: String,
        email: String,
        password: String,
        confirmation: String,
        termsAccepted: Boolean,
    ): String {
        AuthValidation.registration(name, email, password, confirmation, termsAccepted).valueOrThrow()
        return repository.register(name.trim(), checkNotNull(AuthValidation.normalizedEmail(email)), password)
    }

    suspend fun signIn(email: String, password: String): String {
        AuthValidation.login(email, password).valueOrThrow()
        return repository.signIn(checkNotNull(AuthValidation.normalizedEmail(email)), password)
    }

    suspend fun completeRegistrationProfile(userId: String, name: String) =
        repository.completeRegistrationProfile(userId, AuthValidation.profileName(name).valueOrThrow())

    suspend fun unverifiedEmail(userId: String, refresh: Boolean) =
        repository.unverifiedEmail(userId, refresh)

    suspend fun sendVerificationEmail(userId: String) = repository.sendVerificationEmail(userId)

    suspend fun currentUserId() = repository.currentUserId()

    suspend fun signOut() = repository.signOut()

    fun observeAuthState() = repository.observeAuthState()
}
