package com.parzij.recurra.domain.usecase.auth

import com.parzij.recurra.domain.model.ValidationError
import com.parzij.recurra.domain.model.ValidationResult
import java.net.IDN
import java.util.Locale

object AuthValidation {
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
    ): ValidationResult<Unit> {
        val errors = buildSet {
            if (profileName(name) is ValidationResult.Invalid) add(ValidationError.NAME_REQUIRED)
            if (normalizedEmail(email) == null) add(ValidationError.INVALID_EMAIL)
            if (password.length < 6) add(ValidationError.PASSWORD_TOO_SHORT)
            if (password != confirmation) add(ValidationError.PASSWORDS_DO_NOT_MATCH)
            if (!termsAccepted) add(ValidationError.TERMS_NOT_ACCEPTED)
        }
        return if (errors.isEmpty()) ValidationResult.Valid(Unit) else ValidationResult.Invalid(errors)
    }

    fun profileName(name: String): ValidationResult<String> =
        if (name.isBlank()) ValidationResult.Invalid(setOf(ValidationError.NAME_REQUIRED))
        else ValidationResult.Valid(name.trim())

    fun login(email: String, password: String): ValidationResult<Unit> {
        val errors = buildSet {
            if (normalizedEmail(email) == null) add(ValidationError.INVALID_EMAIL)
            if (password.isEmpty()) add(ValidationError.PASSWORD_REQUIRED)
        }
        return if (errors.isEmpty()) ValidationResult.Valid(Unit) else ValidationResult.Invalid(errors)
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
