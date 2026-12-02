package com.parzij.recurra.domain.repository

import com.parzij.recurra.domain.model.User
import kotlinx.coroutines.flow.Flow

interface UserRepository {
    suspend fun getProfile(): User?
    fun observeProfile(): Flow<User?>
    suspend fun ensureProfile(): User
}
