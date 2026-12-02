package com.parzij.recurra.ui.session

import com.parzij.recurra.domain.model.BillingPeriod
import com.parzij.recurra.domain.model.ExpenseSummary
import com.parzij.recurra.domain.model.PlannedPayment
import com.parzij.recurra.domain.model.Subscription
import com.parzij.recurra.ui.home.HomeStatisticsUi
import com.parzij.recurra.ui.home.NextPaymentUi
import com.parzij.recurra.ui.home.SubscriptionStatus
import com.parzij.recurra.ui.home.SubscriptionUi
import com.parzij.recurra.ui.payments.PaymentUi
import com.parzij.recurra.ui.payments.formatPaymentDate
import com.parzij.recurra.ui.subscriptions.BillingPeriod as UiBillingPeriod
import java.text.NumberFormat
import java.util.Locale

// NumberFormat is mutable, so each calling thread owns its formatter.
private val rubleFormatter = ThreadLocal.withInitial {
    NumberFormat.getIntegerInstance(Locale.forLanguageTag("ru-RU"))
}

internal fun Long.asRubleText(): String =
    "${checkNotNull(rubleFormatter.get()).format(this)} ₽"

internal fun BillingPeriod.toUiPeriod(): UiBillingPeriod = when (this) {
    BillingPeriod.MONTH -> UiBillingPeriod.MONTH
    BillingPeriod.QUARTER -> UiBillingPeriod.THREE_MONTHS
    BillingPeriod.HALF_YEAR -> UiBillingPeriod.SIX_MONTHS
    BillingPeriod.YEAR -> UiBillingPeriod.YEAR
}

internal fun Subscription.toUi(): SubscriptionUi = SubscriptionUi(
    id, title, price.asRubleText(), title.initial(), billingPeriod.toUiPeriod(),
    SubscriptionStatus.valueOf(status.name), firstPaymentDate,
)

internal fun PlannedPayment.toUi(): PaymentUi =
    PaymentUi("${date}/$subscriptionId", date, title, amount.asRubleText(), subscriptionId)

internal fun PlannedPayment.toNextPaymentUi(): NextPaymentUi {
    val (day, month) = formatPaymentDate(date)
    return NextPaymentUi("$title · $day $month", amount.asRubleText(), subscriptionId)
}

internal fun ExpenseSummary.toUi(): HomeStatisticsUi =
    HomeStatisticsUi(averageMonthlyExpenses.asRubleText(), projectedYearlyExpenses.asRubleText())

private fun String.initial(): String = trim().firstOrNull()?.uppercaseChar()?.toString().orEmpty()

internal fun UiBillingPeriod.toDomainPeriod(): BillingPeriod =
    BillingPeriod.entries.single { it.months == months }
