package com.parzij.recurra.domain.usecase.payment

import com.parzij.recurra.domain.model.PlannedPayment
import com.parzij.recurra.domain.model.Subscription
import com.parzij.recurra.domain.model.SubscriptionStatus
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

object PlannedPaymentUseCases {
    private val paymentOrder = compareBy(PlannedPayment::date, PlannedPayment::subscriptionId)

    fun nextPayment(subscription: Subscription, from: LocalDate): PlannedPayment? =
        paymentsFor(subscription, from, LocalDate.MAX).firstOrNull()

    fun nextPayment(subscriptions: Iterable<Subscription>, from: LocalDate): PlannedPayment? =
        subscriptions.asSequence().mapNotNull { nextPayment(it, from) }.minWithOrNull(paymentOrder)

    fun paymentsInRange(
        subscriptions: Iterable<Subscription>,
        startInclusive: LocalDate,
        endInclusive: LocalDate,
    ): List<PlannedPayment> =
        paymentsIn(subscriptions, startInclusive, endInclusive).toMutableList().apply { sortWith(paymentOrder) }

    fun totalInRange(
        subscriptions: Iterable<Subscription>,
        startInclusive: LocalDate,
        endInclusive: LocalDate,
    ): Long =
        totalAmount(paymentsIn(subscriptions, startInclusive, endInclusive).asIterable())

    fun totalAmount(payments: Iterable<PlannedPayment>): Long =
        payments.fold(0L) { total, payment -> Math.addExact(total, payment.amount) }

    fun totalForMonth(subscriptions: Iterable<Subscription>, month: YearMonth): Long =
        totalInRange(subscriptions, month.atDay(1), month.atEndOfMonth())

    private fun paymentsIn(
        subscriptions: Iterable<Subscription>,
        startInclusive: LocalDate,
        endInclusive: LocalDate,
    ): Sequence<PlannedPayment> {
        require(startInclusive <= endInclusive)
        return subscriptions.asSequence().flatMap { paymentsFor(it, startInclusive, endInclusive) }
    }

    private fun paymentsFor(
        subscription: Subscription,
        startInclusive: LocalDate,
        endInclusive: LocalDate,
    ): Sequence<PlannedPayment> = sequence {
        val anchor = subscription.firstPaymentDate
        if (subscription.status != SubscriptionStatus.ACTIVE || anchor > endInclusive) return@sequence

        val anchorMonth = YearMonth.from(anchor)
        val periodMonths = subscription.billingPeriod.months.toLong()
        val monthsToStart = anchorMonth.until(YearMonth.from(startInclusive), ChronoUnit.MONTHS)
        val monthsToEnd = anchorMonth.until(YearMonth.from(endInclusive), ChronoUnit.MONTHS)
        var offset = (monthsToStart.coerceAtLeast(0L) / periodMonths) * periodMonths

        while (offset <= monthsToEnd) {
            val date = anchor.plusMonths(offset)
            if (date > endInclusive) break
            if (date >= startInclusive) {
                yield(PlannedPayment(subscription.id, subscription.title, subscription.price, date))
            }
            offset += periodMonths
        }
    }
}
