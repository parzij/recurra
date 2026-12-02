package com.parzij.recurra.domain.model

sealed interface AuthState {
    data object Initializing : AuthState
    data object SignedOut : AuthState
    data class SignedIn(val userId: String) : AuthState
}
