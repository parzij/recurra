package com.parzij.recurra.domain.usecase.auth

import com.parzij.recurra.domain.model.ValidationError
import com.parzij.recurra.domain.model.ValidationResult
import java.net.IDN
import java.util.Locale

object AuthValidation {
    internal const val MIN_PASSWORD_LENGTH = 8

    private val localPart = Regex("[A-Za-z0-9!#$%&'*+/=?^_`{|}~-]+")
    private val domainLabel = Regex("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")
    private val delegatedTlds by lazy {
        checkNotNull(AuthValidation::class.java.getResourceAsStream("/recurra-iana-tlds.txt"))
            .bufferedReader().useLines { lines ->
                lines.filter { it.isNotBlank() && !it.startsWith("#") }
                    .map { it.lowercase(Locale.ROOT) }
                    .toSet()
            }
    }

    fun registration(
        name: String,
        email: String,
        password: String,
        confirmation: String,
        termsAccepted: Boolean,
    ): ValidationResult<Unit> =
        validatedRegistrationEmail(name, email, password, confirmation, termsAccepted).withoutValue()

    internal fun validatedRegistrationEmail(
        name: String,
        email: String,
        password: String,
        confirmation: String,
        termsAccepted: Boolean,
    ): ValidationResult<String> {
        val normalized = normalizedEmail(email)
        val errors = buildSet {
            if (profileName(name) is ValidationResult.Invalid) add(ValidationError.NAME_REQUIRED)
            if (normalized == null) add(ValidationError.INVALID_EMAIL)
            if (password.length < MIN_PASSWORD_LENGTH) add(ValidationError.PASSWORD_TOO_SHORT)
            if (password != confirmation) add(ValidationError.PASSWORDS_DO_NOT_MATCH)
            if (!termsAccepted) add(ValidationError.TERMS_NOT_ACCEPTED)
        }
        return if (normalized != null && errors.isEmpty()) ValidationResult.Valid(normalized)
        else ValidationResult.Invalid(errors)
    }

    fun profileName(name: String): ValidationResult<String> =
        if (name.isBlank()) ValidationResult.Invalid(setOf(ValidationError.NAME_REQUIRED))
        else ValidationResult.Valid(name.trim())

    fun login(email: String, password: String): ValidationResult<Unit> =
        validatedLoginEmail(email, password).withoutValue()

    internal fun validatedLoginEmail(email: String, password: String): ValidationResult<String> {
        val normalized = normalizedEmail(email)
        val errors = buildSet {
            if (normalized == null) add(ValidationError.INVALID_EMAIL)
            if (password.isEmpty()) add(ValidationError.PASSWORD_REQUIRED)
            else if (password.length < MIN_PASSWORD_LENGTH) add(ValidationError.PASSWORD_TOO_SHORT)
        }
        return if (normalized != null && errors.isEmpty()) ValidationResult.Valid(normalized)
        else ValidationResult.Invalid(errors)
    }

    private fun ValidationResult<String>.withoutValue(): ValidationResult<Unit> = when (this) {
        is ValidationResult.Valid -> ValidationResult.Valid(Unit)
        is ValidationResult.Invalid -> this
    }

    internal fun normalizedEmail(email: String): String? {
        val parts = email.trim().split('@', limit = 3)
        if (parts.size != 2) return null
        val (local, domain) = parts
        if (local.length !in 1..64 || !local.split('.').all(localPart::matches)) return null
        val asciiDomain = try {
            IDN.toASCII(domain, IDN.USE_STD3_ASCII_RULES).lowercase(Locale.ROOT)
        } catch (_: IllegalArgumentException) {
            return null
        }
        val labels = asciiDomain.split('.')
        if (local.length + asciiDomain.length + 1 > 254 || labels.size < 2 ||
            !labels.all(domainLabel::matches) || labels.last() !in delegatedTlds
        ) return null
        return "$local@$asciiDomain"
    }
}
