package com.parzij.recurra.domain.usecase.auth

import com.parzij.recurra.domain.repository.UserRepository

class ProfileUseCases(private val repository: UserRepository) {
    suspend fun getProfile() = repository.getProfile()

    fun observeProfile() = repository.observeProfile()

    suspend fun ensureProfile() = repository.ensureProfile()
}
