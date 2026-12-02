package com.parzij.recurra.domain.model

sealed interface ValidationResult<out T> {
    data class Valid<T>(val value: T) : ValidationResult<T>
    data class Invalid(val errors: Set<ValidationError>) : ValidationResult<Nothing>
}

enum class ValidationError {
    NAME_REQUIRED,
    INVALID_EMAIL,
    PASSWORD_REQUIRED,
    PASSWORD_TOO_SHORT,
    PASSWORDS_DO_NOT_MATCH,
    TERMS_NOT_ACCEPTED,
    TITLE_REQUIRED,
    INVALID_PRICE,
    PRICE_OUT_OF_RANGE,
    FIRST_PAYMENT_DATE_REQUIRED,
    BILLING_PERIOD_REQUIRED,
}

class DomainValidationException(val errors: Set<ValidationError>) :
    IllegalArgumentException(errors.joinToString())

internal fun <T> ValidationResult<T>.valueOrThrow(): T =
    when (this) {
        is ValidationResult.Valid -> value
        is ValidationResult.Invalid -> throw DomainValidationException(errors)
    }
