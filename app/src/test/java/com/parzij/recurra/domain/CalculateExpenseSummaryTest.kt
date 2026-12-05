package com.parzij.recurra.domain

import com.parzij.recurra.domain.model.BillingPeriod
import com.parzij.recurra.domain.model.ExpenseSummary
import com.parzij.recurra.domain.model.Subscription
import com.parzij.recurra.domain.model.SubscriptionStatus
import com.parzij.recurra.domain.usecase.payment.PlannedPaymentUseCases
import com.parzij.recurra.domain.usecase.statistics.CalculateExpenseSummary
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CalculateExpenseSummaryTest {
    private val firstDate = LocalDate.of(2026, 1, 31)

    @Test
    fun computesMonthlyAndYearlyForAllPeriodsAndCountsPaused() {
        val active = listOf(
            subscription(100, BillingPeriod.MONTH),
            subscription(300, BillingPeriod.QUARTER),
            subscription(600, BillingPeriod.HALF_YEAR),
            subscription(1200, BillingPeriod.YEAR),
        )
        val paused = subscription(999, BillingPeriod.MONTH).copy(id = "paused", status = SubscriptionStatus.PAUSED)
        assertEquals(ExpenseSummary(400, 4800, 4, 5), CalculateExpenseSummary(active + paused))
        assertEquals(ExpenseSummary(0, 0, 0, 1), CalculateExpenseSummary(listOf(paused)))
        assertEquals(ExpenseSummary(0, 0, 0, 0), CalculateExpenseSummary(emptyList()))
    }

    @Test
    fun roundsOnceAfterSummingAndUsesHalfUp() {
        val monthly = subscription(99, BillingPeriod.MONTH)
        val trial = subscription(0, BillingPeriod.MONTH).copy(id = "trial")
        assertEquals(ExpenseSummary(99, 1188, 2, 2), CalculateExpenseSummary(listOf(monthly, trial)))
        assertEquals(99L, PlannedPaymentUseCases.totalForMonth(listOf(monthly, trial), YearMonth.from(firstDate)))
        val displayedSubscriptions = listOf(
            subscription(2_000, BillingPeriod.MONTH),
            subscription(200, BillingPeriod.MONTH),
            subscription(390, BillingPeriod.MONTH),
            subscription(550, BillingPeriod.QUARTER),
        )
        assertEquals(ExpenseSummary(2_773, 33_280, 4, 4), CalculateExpenseSummary(displayedSubscriptions))
        val quarter = subscription(1, BillingPeriod.QUARTER)
        val halfYear = subscription(1, BillingPeriod.HALF_YEAR)
        assertEquals(ExpenseSummary(1, 6, 2, 2), CalculateExpenseSummary(listOf(quarter, halfYear)))
        assertEquals(ExpenseSummary(0, 5, 2, 2), CalculateExpenseSummary(listOf(quarter, subscription(1, BillingPeriod.YEAR))))
    }

    @Test
    fun distinguishesCalendarMonthPaymentsFromMonthlyAverage() {
        val yearly = listOf(subscription(1200, BillingPeriod.YEAR))
        assertEquals(100L, CalculateExpenseSummary(yearly).averageMonthlyExpenses)
        assertEquals(1200L, PlannedPaymentUseCases.totalForMonth(yearly, YearMonth.of(2026, 1)))
        assertEquals(0L, PlannedPaymentUseCases.totalForMonth(yearly, YearMonth.of(2026, 2)))
    }

    @Test
    fun detectsOverflowInYearlyMultiplicationAndAddition() {
        assertThrows(ArithmeticException::class.java) {
            CalculateExpenseSummary(listOf(subscription(Long.MAX_VALUE, BillingPeriod.MONTH)))
        }
        assertThrows(ArithmeticException::class.java) {
            CalculateExpenseSummary(listOf(subscription(Long.MAX_VALUE, BillingPeriod.YEAR), subscription(1, BillingPeriod.YEAR)))
        }
        assertEquals(Long.MAX_VALUE, CalculateExpenseSummary(listOf(subscription(Long.MAX_VALUE, BillingPeriod.YEAR))).projectedYearlyExpenses)
    }

    private fun subscription(price: Long, period: BillingPeriod): Subscription =
        Subscription(period.name, period.name, price, period, firstDate, SubscriptionStatus.ACTIVE)
}
