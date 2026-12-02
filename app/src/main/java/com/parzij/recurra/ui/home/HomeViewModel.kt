package com.parzij.recurra.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parzij.recurra.domain.usecase.payment.PlannedPaymentUseCases
import com.parzij.recurra.domain.usecase.statistics.CalculateExpenseSummary
import com.parzij.recurra.ui.session.SessionSubscriptions
import com.parzij.recurra.ui.session.UiError
import com.parzij.recurra.ui.session.toNextPaymentUi
import com.parzij.recurra.ui.session.toUi
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class HomeUiState(
    val userName: String = "",
    val subscriptions: List<SubscriptionUi> = emptyList(),
    val statistics: HomeStatisticsUi? = null,
    val activeSubscriptionCount: Int? = null,
    val nextPayment: NextPaymentUi? = null,
    val loading: Boolean = true,
    val error: UiError? = null,
)

class HomeViewModel(
    private val session: SessionSubscriptions,
    private val today: () -> LocalDate = LocalDate::now,
    private val expenses: CalculateExpenseSummary = CalculateExpenseSummary,
    private val payments: PlannedPaymentUseCases = PlannedPaymentUseCases,
) : ViewModel() {
    private val currentDate = MutableStateFlow(today())

    val uiState = combine(session.screenData, currentDate) { data, date ->
        val items = data.subscriptions
        val base = HomeUiState(
            userName = data.user?.name.orEmpty(),
            loading = data.loading,
            error = data.error,
        )
        if (items == null) base else {
            val withSubscriptions = base.copy(
                subscriptions = items.map { it.toUi() },
                nextPayment = payments.nextPayment(items, date)?.toNextPaymentUi(),
            )
            try {
                val summary = expenses(items)
                withSubscriptions.copy(statistics = summary.toUi(), activeSubscriptionCount = summary.activeSubscriptionCount)
            } catch (_: ArithmeticException) {
                withSubscriptions.copy(error = UiError.FinancialOverflow)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, HomeUiState())

    fun refreshDate() {
        currentDate.value = today()
    }

    fun retry() {
        refreshDate()
        session.retry()
    }
}
