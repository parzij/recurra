package com.parzij.recurra.ui.payments

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parzij.recurra.domain.usecase.payment.PlannedPaymentUseCases
import com.parzij.recurra.ui.session.SessionSubscriptions
import com.parzij.recurra.ui.session.UiError
import com.parzij.recurra.ui.session.asRubleText
import com.parzij.recurra.ui.session.toUi
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class PaymentsUiState(
    val userName: String = "",
    val payments: List<PaymentUi> = emptyList(),
    val monthlyTotal: String? = null,
    val paymentCount: Int = 0,
    val loading: Boolean = true,
    val error: UiError? = null,
)

class PaymentsViewModel(
    private val session: SessionSubscriptions,
    private val today: () -> LocalDate = LocalDate::now,
    private val plannedPayments: PlannedPaymentUseCases = PlannedPaymentUseCases,
) : ViewModel() {
    private val month = MutableStateFlow(YearMonth.from(today()))

    val uiState = combine(session.screenData, month) { data, selectedMonth ->
        val items = data.subscriptions
        val base = PaymentsUiState(
            userName = data.user?.name.orEmpty(),
            loading = data.loading,
            error = data.error,
        )
        if (items == null) base else {
            val payments = plannedPayments.paymentsInRange(items, selectedMonth.atDay(1), selectedMonth.atEndOfMonth())
            val withPayments = base.copy(payments = payments.map { it.toUi() }, paymentCount = payments.size)
            try {
                withPayments.copy(monthlyTotal = plannedPayments.totalAmount(payments).asRubleText())
            } catch (_: ArithmeticException) {
                withPayments.copy(error = UiError.FinancialOverflow)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, PaymentsUiState())

    fun refreshDate() {
        month.value = YearMonth.from(today())
    }

    fun retry() {
        refreshDate()
        session.retry()
    }
}
