package com.parzij.recurra.domain.usecase.subscription

import com.parzij.recurra.domain.model.BillingPeriod
import com.parzij.recurra.domain.model.SubscriptionDetails
import com.parzij.recurra.domain.model.ValidationError
import com.parzij.recurra.domain.model.ValidationResult
import java.time.LocalDate

object SubscriptionValidation {
    fun validate(
        title: String,
        price: String,
        firstPaymentDate: LocalDate?,
        billingPeriod: BillingPeriod?,
    ): ValidationResult<SubscriptionDetails> {
        val errors = mutableSetOf<ValidationError>()
        val trimmedTitle = title.trim()
        val digits = price.trim()
        val amount = digits.toLongOrNull()

        if (trimmedTitle.isEmpty()) errors.add(ValidationError.TITLE_REQUIRED)
        when {
            digits.isEmpty() || digits.any { it !in '0'..'9' } ->
                errors.add(ValidationError.INVALID_PRICE)
            amount == null -> errors.add(ValidationError.PRICE_OUT_OF_RANGE)
            amount == 0L -> errors.add(ValidationError.INVALID_PRICE)
        }
        if (firstPaymentDate == null) errors.add(ValidationError.FIRST_PAYMENT_DATE_REQUIRED)
        if (billingPeriod == null) errors.add(ValidationError.BILLING_PERIOD_REQUIRED)
        if (errors.isNotEmpty()) return ValidationResult.Invalid(errors)

        return ValidationResult.Valid(
            SubscriptionDetails(
                trimmedTitle,
                checkNotNull(amount),
                checkNotNull(billingPeriod),
                checkNotNull(firstPaymentDate),
            ),
        )
    }
}
