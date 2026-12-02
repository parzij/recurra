package com.parzij.recurra.domain.model

class RepositoryException(
    val reason: RepositoryError,
    message: String = reason.name,
    cause: Throwable? = null,
) : IllegalStateException(message, cause)

enum class RepositoryError {
    UNAUTHENTICATED,
    INVALID_CREDENTIALS,
    ACCOUNT_ALREADY_EXISTS,
    NETWORK_UNAVAILABLE,
    PERMISSION_DENIED,
    NOT_FOUND,
    INVALID_DOCUMENT,
    PROFILE_IDENTITY_INCOMPLETE,
    SESSION_CHANGED,
    SERVICE_FAILURE,
}

class RegistrationProfileException(val userId: String, cause: Throwable) :
    IllegalStateException("Account created, but its display name could not be saved", cause)
