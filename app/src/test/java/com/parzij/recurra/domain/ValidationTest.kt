package com.parzij.recurra.domain

import com.parzij.recurra.domain.model.BillingPeriod
import com.parzij.recurra.domain.model.ValidationError
import com.parzij.recurra.domain.model.ValidationResult
import com.parzij.recurra.domain.usecase.auth.AuthValidation
import com.parzij.recurra.domain.usecase.subscription.SubscriptionValidation
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class ValidationTest {
    private val date = LocalDate.of(2026, 1, 31)

    @Test
    fun acceptsValidRegistrationAndPreservesPasswordSpacesDuringComparison() {
        assertEquals(
            ValidationResult.Valid(Unit),
            AuthValidation.registration("Ира", " ira@example.com ", " 123456 ", " 123456 ", true),
        )
    }

    @Test
    fun validatesDelegatedDomainAndNormalizesInternationalizedDomains() {
        for (invalid in listOf("test@test.hahah", "test@-example.com", "a..b@example.com", "a@example.com.")) {
            assertEquals(
                ValidationResult.Invalid(setOf(ValidationError.INVALID_EMAIL)),
                AuthValidation.registration("Ира", invalid, "password", "password", true),
            )
        }
        assertEquals("a+tag@mail.example.com", AuthValidation.normalizedEmail("a+tag@Mail.Example.COM"))
        assertEquals("a@xn--e1afmkfd.xn--p1ai", AuthValidation.normalizedEmail("a@пример.рф"))
    }

    @Test
    fun reportsInvalidNameEmailAndShortPassword() {
        reportsPasswordMismatchAndMissingConsent()
        assertEquals(
            ValidationResult.Invalid(
                setOf(ValidationError.NAME_REQUIRED, ValidationError.INVALID_EMAIL, ValidationError.PASSWORD_TOO_SHORT),
            ),
            AuthValidation.registration(" ", "ira@", "12345", "12345", true),
        )
    }

    private fun reportsPasswordMismatchAndMissingConsent() {
        assertEquals(
            ValidationResult.Invalid(setOf(ValidationError.PASSWORDS_DO_NOT_MATCH, ValidationError.TERMS_NOT_ACCEPTED)),
            AuthValidation.registration("Ира", "ira@example.com", "password ", "password", false),
        )
    }

    @Test
    fun loginRequiresValidEmailAndAtLeastEightPasswordCharacters() {
        assertEquals(
            ValidationResult.Invalid(setOf(ValidationError.INVALID_EMAIL, ValidationError.PASSWORD_REQUIRED)),
            AuthValidation.login("", ""),
        )
        assertEquals(
            ValidationResult.Invalid(setOf(ValidationError.PASSWORD_TOO_SHORT)),
            AuthValidation.login("ira@example.com", "1234567"),
        )
        assertEquals(ValidationResult.Valid(Unit), AuthValidation.login("ira@example.com", "12345678"))
    }

    @Test
    fun subscriptionReportsMissingTitleDateAndPeriod() {
        assertEquals(
            ValidationResult.Invalid(
                setOf(
                    ValidationError.TITLE_REQUIRED,
                    ValidationError.FIRST_PAYMENT_DATE_REQUIRED,
                    ValidationError.BILLING_PERIOD_REQUIRED,
                ),
            ),
            SubscriptionValidation.validate(" ", "1", null, null),
        )
    }

    @Test
    fun rejectsEmptyNegativeOrMalformedPrices() {
        for (price in listOf("", " ", "-100", "-0,01", "99,50", "99.50", "99,", "99.", "99,0", "99.0", "1e2", "1,2.3")) {
            assertEquals(
                price,
                ValidationResult.Invalid(setOf(ValidationError.INVALID_PRICE)),
                SubscriptionValidation.validate("Music", price, date, BillingPeriod.MONTH),
            )
        }
    }

    @Test
    fun validatesFreeTrialsAndWholeRubleBoundsForAllPeriods() {
        for (period in BillingPeriod.entries) {
            for (price in listOf(0L, 1L, 99L, Long.MAX_VALUE)) {
                val result = SubscriptionValidation.validate(" Music ", price.toString(), date, period)
                val details = (result as ValidationResult.Valid).value
                assertEquals("Music", details.title)
                assertEquals(price, details.price)
                assertEquals(date, details.firstPaymentDate)
                assertEquals(period, details.billingPeriod)
            }
        }
        assertEquals(
            ValidationResult.Invalid(setOf(ValidationError.PRICE_OUT_OF_RANGE)),
            SubscriptionValidation.validate("Music", "9223372036854775808", date, BillingPeriod.MONTH),
        )
    }
}
