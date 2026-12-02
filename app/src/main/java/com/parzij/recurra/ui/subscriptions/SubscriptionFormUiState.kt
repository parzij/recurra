package com.parzij.recurra.ui.subscriptions

import com.parzij.recurra.domain.model.BillingPeriod as DomainBillingPeriod
import com.parzij.recurra.domain.model.Subscription
import com.parzij.recurra.domain.model.ValidationError
import com.parzij.recurra.domain.model.ValidationResult
import com.parzij.recurra.domain.usecase.subscription.SubscriptionValidation
import com.parzij.recurra.ui.session.UiError
import com.parzij.recurra.ui.session.toUiPeriod
import java.time.LocalDate

data class SubscriptionDraft(
    val title: String = "",
    val price: String = "",
    val firstPaymentDate: LocalDate? = null,
    val billingPeriod: DomainBillingPeriod = DomainBillingPeriod.MONTH,
)

sealed interface SubscriptionSubmission {
    data object Idle : SubscriptionSubmission
    data object Saving : SubscriptionSubmission
    data class Failed(val error: UiError) : SubscriptionSubmission
    data class Confirmed(val result: SubscriptionResult) : SubscriptionSubmission
    data object Finished : SubscriptionSubmission
}

data class SubscriptionResult(val sequence: Long, val subscriptionId: String, val action: SubscriptionAction)

enum class SubscriptionAction { CREATE, EDIT, PAUSE, RESUME, DELETE }

internal fun Subscription.toDraft() =
    SubscriptionDraft(title, price.toString(), firstPaymentDate, billingPeriod)

internal fun SubscriptionSubmission.canSubmit(): Boolean =
    this == SubscriptionSubmission.Idle || this is SubscriptionSubmission.Failed

internal fun SubscriptionDraft.toForm(): AddSubscriptionForm =
    AddSubscriptionForm(title, price, firstPaymentDate, billingPeriod.toUiPeriod())


internal fun SubscriptionDraft.validationErrors(): Set<ValidationError> =
    when (val result = SubscriptionValidation.validate(title, price, firstPaymentDate, billingPeriod)) {
        is ValidationResult.Invalid -> result.errors
        is ValidationResult.Valid -> emptySet()
    }

internal fun SubscriptionDraft.visibleErrors(errors: Set<ValidationError>): Set<ValidationError> =
    errors.filterTo(mutableSetOf()) { error ->
        when (error) {
            ValidationError.INVALID_PRICE, ValidationError.PRICE_OUT_OF_RANGE -> price.isNotEmpty()
            ValidationError.TITLE_REQUIRED -> title.isNotEmpty()
            else -> false
        }
    }
