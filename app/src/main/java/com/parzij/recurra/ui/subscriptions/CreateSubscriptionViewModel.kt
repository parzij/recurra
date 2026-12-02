package com.parzij.recurra.ui.subscriptions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parzij.recurra.domain.model.BillingPeriod as DomainBillingPeriod
import com.parzij.recurra.domain.model.DomainValidationException
import com.parzij.recurra.domain.model.RepositoryError
import com.parzij.recurra.domain.model.ValidationError
import com.parzij.recurra.domain.usecase.subscription.SubscriptionUseCases
import com.parzij.recurra.ui.session.SessionSubscriptions
import com.parzij.recurra.ui.session.UiError
import com.parzij.recurra.ui.session.readySession
import com.parzij.recurra.ui.session.toUiError
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CreateSubscriptionUiState(
    val draft: SubscriptionDraft = SubscriptionDraft(),
    val fieldErrors: Set<ValidationError> = emptySet(),
    val submission: SubscriptionSubmission = SubscriptionSubmission.Idle,
)

class CreateSubscriptionViewModel(
    private val useCases: SubscriptionUseCases,
    private val session: SessionSubscriptions,
) : ViewModel() {
    private val owner = session.authState.value.readySession()?.sessionId
    private val state = MutableStateFlow(CreateSubscriptionUiState())
    val uiState = state.asStateFlow()
    private var saveJob: Job? = null

    init {
        viewModelScope.launch {
            session.authState.collect {
                if (!isCurrent()) {
                    saveJob?.cancel()
                    state.value = CreateSubscriptionUiState(
                        submission = SubscriptionSubmission.Failed(UiError.Repository(RepositoryError.SESSION_CHANGED)),
                    )
                }
            }
        }
    }

    fun changeTitle(title: String) = change(ValidationError.TITLE_REQUIRED) { copy(title = title) }
    fun changePrice(price: String) = change(ValidationError.INVALID_PRICE, ValidationError.PRICE_OUT_OF_RANGE) { copy(price = price) }
    fun changeDate(date: LocalDate?) = change(ValidationError.FIRST_PAYMENT_DATE_REQUIRED) { copy(firstPaymentDate = date) }
    fun changePeriod(period: DomainBillingPeriod) = change(ValidationError.BILLING_PERIOD_REQUIRED) { copy(billingPeriod = period) }

    fun submit() {
        val current = state.value
        if (!isCurrent() || !current.submission.canSubmit()) return
        state.value = current.copy(fieldErrors = emptySet(), submission = SubscriptionSubmission.Saving)
        saveJob = viewModelScope.launch {
            try {
                session.requireCurrent(owner)
                val draft = current.draft
                val saved = useCases.createSubscription(draft.title, draft.price, draft.firstPaymentDate, draft.billingPeriod)
                if (isCurrent()) state.value = state.value.copy(
                    submission = SubscriptionSubmission.Confirmed(SubscriptionResult(1, saved.id, SubscriptionAction.CREATE)),
                )
            } catch (error: DomainValidationException) {
                if (isCurrent()) state.value = state.value.copy(
                    fieldErrors = error.errors,
                    submission = SubscriptionSubmission.Idle,
                )
            } catch (error: Exception) {
                val uiError = error.toUiError()
                if (isCurrent()) state.value = state.value.copy(submission = SubscriptionSubmission.Failed(uiError))
            }
        }
    }

    fun acknowledgeResult(sequence: Long) {
        val result = state.value.submission as? SubscriptionSubmission.Confirmed ?: return
        if (result.result.sequence == sequence) state.value = state.value.copy(submission = SubscriptionSubmission.Finished)
    }

    private fun change(vararg errors: ValidationError, transform: SubscriptionDraft.() -> SubscriptionDraft) {
        val current = state.value
        if (!isCurrent() || !current.submission.canSubmit()) return
        state.value = current.copy(draft = current.draft.transform(), fieldErrors = current.fieldErrors - errors.toSet())
    }

    private fun isCurrent(): Boolean = owner != null && session.authState.value.readySession()?.sessionId == owner
}
