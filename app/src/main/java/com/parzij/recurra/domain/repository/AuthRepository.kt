package com.parzij.recurra.domain.repository

import com.parzij.recurra.domain.model.AuthState
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    suspend fun register(name: String, email: String, password: String): String
    suspend fun signIn(email: String, password: String): String
    suspend fun completeRegistrationProfile(userId: String, name: String)
    /** Returns the address awaiting confirmation, or null when it has been verified. */
    suspend fun unverifiedEmail(userId: String, refresh: Boolean): String?
    suspend fun sendVerificationEmail(userId: String)
    suspend fun signOut()
    suspend fun currentUserId(): String?
    fun observeAuthState(): Flow<AuthState>
}
