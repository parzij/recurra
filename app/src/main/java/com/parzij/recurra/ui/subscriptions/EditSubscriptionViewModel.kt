package com.parzij.recurra.ui.subscriptions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parzij.recurra.domain.model.BillingPeriod as DomainBillingPeriod
import com.parzij.recurra.domain.model.DomainValidationException
import com.parzij.recurra.domain.model.RepositoryError
import com.parzij.recurra.domain.model.SubscriptionStatus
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

data class EditSubscriptionUiState(
    val subscriptionId: String,
    val draft: SubscriptionDraft? = null,
    val status: SubscriptionStatus? = null,
    val loading: Boolean = true,
    val missing: Boolean = false,
    val loadError: UiError? = null,
    val fieldErrors: Set<ValidationError> = emptySet(),
    val submission: SubscriptionSubmission = SubscriptionSubmission.Idle,
)

class EditSubscriptionViewModel(
    private val subscriptionId: String,
    private val useCases: SubscriptionUseCases,
    private val session: SessionSubscriptions,
) : ViewModel() {
    private val owner = session.authState.value.readySession()?.sessionId
    private val state = MutableStateFlow(EditSubscriptionUiState(subscriptionId))
    val uiState = state.asStateFlow()
    private var loadJob: Job? = null
    private var operationJob: Job? = null
    private var resultSequence = 0L

    init {
        viewModelScope.launch {
            session.authState.collect {
                if (!isCurrent()) {
                    loadJob?.cancel()
                    operationJob?.cancel()
                    state.value = EditSubscriptionUiState(
                        subscriptionId,
                        loading = false,
                        loadError = UiError.Repository(RepositoryError.SESSION_CHANGED),
                    )
                }
            }
        }
        viewModelScope.launch {
            session.state.collect { snapshot ->
                val current = state.value
                if (isCurrent() && snapshot.sessionId == owner && snapshot.subscriptions != null &&
                    !current.loading && current.submission.canSubmit()
                ) {
                    val updated = snapshot.subscriptions.firstOrNull { it.id == subscriptionId }
                    if (updated != null && current.draft != null && !current.missing) {
                        state.value = current.copy(status = updated.status)
                    } else if (updated == null && current.draft != null && !current.missing) {
                        load()
                    }
                }
            }
        }
        load()
    }

    fun changeTitle(title: String) = change(ValidationError.TITLE_REQUIRED) { copy(title = title) }
    fun changePrice(price: String) = change(ValidationError.INVALID_PRICE, ValidationError.PRICE_OUT_OF_RANGE) { copy(price = price) }
    fun changeDate(date: LocalDate?) = change(ValidationError.FIRST_PAYMENT_DATE_REQUIRED) { copy(firstPaymentDate = date) }
    fun changePeriod(period: DomainBillingPeriod) = change(ValidationError.BILLING_PERIOD_REQUIRED) { copy(billingPeriod = period) }

    fun retryLoad() {
        session.retry()
        load()
    }

    fun save() = submit(SubscriptionAction.EDIT) { draft ->
        useCases.updateSubscription(subscriptionId, draft.title, draft.price, draft.firstPaymentDate, draft.billingPeriod)
    }

    fun pause() {
        if (state.value.status == SubscriptionStatus.ACTIVE) {
            submit(SubscriptionAction.PAUSE) { useCases.pauseSubscription(subscriptionId) }
        }
    }

    fun resume() {
        if (state.value.status == SubscriptionStatus.PAUSED) {
            submit(SubscriptionAction.RESUME) { useCases.resumeSubscription(subscriptionId) }
        }
    }

    fun delete() = submit(SubscriptionAction.DELETE) { useCases.deleteSubscription(subscriptionId) }

    fun acknowledgeResult(sequence: Long) {
        val current = state.value
        val confirmed = current.submission as? SubscriptionSubmission.Confirmed ?: return
        if (confirmed.result.sequence != sequence) return
        val submission = when (confirmed.result.action) {
            SubscriptionAction.PAUSE, SubscriptionAction.RESUME -> SubscriptionSubmission.Idle
            else -> SubscriptionSubmission.Finished
        }
        state.value = current.copy(submission = submission)
        if (submission == SubscriptionSubmission.Idle) checkForRemoval()
    }

    private fun checkForRemoval() {
        val snapshot = session.state.value
        if (snapshot.sessionId == owner && snapshot.subscriptions?.none { it.id == subscriptionId } == true) {
            load()
        }
    }

    private fun load() {
        val current = state.value
        if (!isCurrent() || loadJob?.isActive == true || !current.submission.canSubmit()) return
        state.value = current.copy(loading = true, loadError = null)
        loadJob = viewModelScope.launch {
            try {
                session.requireCurrent(owner)
                val subscription = useCases.getSubscription(subscriptionId)
                if (isCurrent()) state.value = state.value.copy(
                    loading = false,
                    missing = subscription == null,
                    draft = state.value.draft ?: subscription?.toDraft(),
                    status = subscription?.status,
                )
            } catch (error: Exception) {
                val uiError = error.toUiError()
                if (isCurrent()) state.value = state.value.copy(loading = false, loadError = uiError)
            }
        }
    }

    private fun submit(action: SubscriptionAction, operation: suspend (SubscriptionDraft) -> Unit) {
        val current = state.value
        val draft = current.draft ?: return
        if (!isCurrent() || current.missing || current.loading || !current.submission.canSubmit()) return
        state.value = current.copy(
            fieldErrors = if (action == SubscriptionAction.EDIT) emptySet() else current.fieldErrors,
            submission = SubscriptionSubmission.Saving,
        )
        operationJob = viewModelScope.launch {
            try {
                session.requireCurrent(owner)
                operation(draft)
                if (isCurrent()) state.value = state.value.copy(
                    status = when (action) {
                        SubscriptionAction.PAUSE -> SubscriptionStatus.PAUSED
                        SubscriptionAction.RESUME -> SubscriptionStatus.ACTIVE
                        else -> state.value.status
                    },
                    submission = SubscriptionSubmission.Confirmed(SubscriptionResult(++resultSequence, subscriptionId, action)),
                )
            } catch (error: DomainValidationException) {
                if (isCurrent()) state.value = state.value.copy(
                    fieldErrors = error.errors,
                    submission = SubscriptionSubmission.Idle,
                )
            } catch (error: Exception) {
                val uiError = error.toUiError()
                if (isCurrent()) state.value = state.value.copy(
                    missing = uiError == UiError.Repository(RepositoryError.NOT_FOUND),
                    submission = SubscriptionSubmission.Failed(uiError),
                )
            }
        }
    }

    private fun change(vararg errors: ValidationError, transform: SubscriptionDraft.() -> SubscriptionDraft) {
        val current = state.value
        val draft = current.draft ?: return
        if (!isCurrent() || current.missing || !current.submission.canSubmit()) return
        state.value = current.copy(draft = draft.transform(), fieldErrors = current.fieldErrors - errors.toSet())
    }

    private fun isCurrent(): Boolean = owner != null && session.authState.value.readySession()?.sessionId == owner
}
