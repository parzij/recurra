package com.parzij.recurra.domain

import com.parzij.recurra.domain.model.BillingPeriod
import com.parzij.recurra.domain.model.PlannedPayment
import com.parzij.recurra.domain.model.Subscription
import com.parzij.recurra.domain.model.SubscriptionStatus
import com.parzij.recurra.domain.usecase.payment.PlannedPaymentUseCases
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class PlannedPaymentUseCasesTest {
    private val january31 = LocalDate.of(2024, 1, 31)
    private val monthly = Subscription("a", "Music", 299L, BillingPeriod.MONTH, january31, SubscriptionStatus.ACTIVE)

    @Test
    fun calculatesEveryPeriodFromTheOriginalDate() {
        val expected = mapOf(
            BillingPeriod.MONTH to january31.withMonth(2).withDayOfMonth(29),
            BillingPeriod.QUARTER to LocalDate.of(2024, 4, 30),
            BillingPeriod.HALF_YEAR to LocalDate.of(2024, 7, 31),
            BillingPeriod.YEAR to LocalDate.of(2025, 1, 31),
        )
        for ((period, nextDate) in expected) {
            assertEquals(
                nextDate,
                PlannedPaymentUseCases.nextPayment(monthly.copy(billingPeriod = period), january31.plusDays(1))?.date,
            )
        }
    }

    @Test
    fun endOfMonthDoesNotDriftAndRangeIncludesBothBounds() {
        annualLeapDayReturnsInTheNextLeapYear()
        val dates = PlannedPaymentUseCases.paymentsInRange(
            listOf(monthly),
            LocalDate.of(2024, 2, 29),
            LocalDate.of(2024, 5, 31),
        ).map(PlannedPayment::date)

        assertEquals(listOf("2024-02-29", "2024-03-31", "2024-04-30", "2024-05-31").map(LocalDate::parse), dates)

        val ordinaryYear = monthly.copy(firstPaymentDate = january31.plusYears(1))
        assertEquals(
            LocalDate.of(2025, 2, 28),
            PlannedPaymentUseCases.nextPayment(ordinaryYear, LocalDate.of(2025, 2, 1))?.date,
        )
    }

    private fun annualLeapDayReturnsInTheNextLeapYear() {
        val leapDay = LocalDate.of(2024, 2, 29)
        val yearly = monthly.copy(billingPeriod = BillingPeriod.YEAR, firstPaymentDate = leapDay)
        assertEquals(LocalDate.of(2025, 2, 28), PlannedPaymentUseCases.nextPayment(yearly, leapDay.plusDays(1))?.date)
        assertEquals(LocalDate.of(2028, 2, 29), PlannedPaymentUseCases.nextPayment(yearly, leapDay.plusYears(4))?.date)
    }

    @Test
    fun includesTodayAndDoesNotGenerateOccurrencesBeforeTheFirstDate() {
        returnsNullIfNextOccurrenceIsBeyondLocalDateLimit()
        val payment = PlannedPaymentUseCases.nextPayment(monthly, january31)
        assertEquals(january31, payment?.date)
        assertEquals(payment, PlannedPaymentUseCases.nextPayment(monthly, january31.minusMonths(24)))
        assertEquals(listOf(payment), PlannedPaymentUseCases.paymentsInRange(listOf(monthly), january31, january31))
        assertEquals(0L, PlannedPaymentUseCases.totalForMonth(listOf(monthly), YearMonth.of(2023, 12)))
    }

    @Test
    fun sortsByDateThenIdAndIdentifiesEachOccurrence() {
        val later = monthly.copy(id = "b", firstPaymentDate = january31.plusDays(1))
        val sameDay = monthly.copy(id = "c")
        val subscriptions = listOf(later, sameDay, monthly)
        val payments = PlannedPaymentUseCases.paymentsInRange(subscriptions, january31, january31.plusMonths(1))

        assertEquals(listOf("a", "c", "b", "a", "c"), payments.map(PlannedPayment::subscriptionId))
        assertEquals(payments.size, payments.map(PlannedPayment::key).toSet().size)
        assertEquals(payments.first(), PlannedPaymentUseCases.nextPayment(subscriptions, january31))
        assertEquals(1495L, PlannedPaymentUseCases.totalInRange(subscriptions, january31, january31.plusMonths(1)))
    }

    @Test
    fun excludesPausedAndEmptyListsAndResumesOriginalCycle() {
        val paused = monthly.copy(status = SubscriptionStatus.PAUSED)
        assertNull(PlannedPaymentUseCases.nextPayment(paused, january31))
        assertNull(PlannedPaymentUseCases.nextPayment(listOf(paused), january31))
        assertNull(PlannedPaymentUseCases.nextPayment(emptyList(), january31))
        assertEquals(emptyList<PlannedPayment>(), PlannedPaymentUseCases.paymentsInRange(listOf(paused), january31, january31))
        assertEquals(0L, PlannedPaymentUseCases.totalForMonth(emptyList(), YearMonth.from(january31)))
        assertEquals(
            LocalDate.of(2024, 3, 31),
            PlannedPaymentUseCases.nextPayment(paused.copy(status = SubscriptionStatus.ACTIVE), january31.plusMonths(2))?.date,
        )
    }

    @Test
    fun rejectsReversedRangesAndDetectsTotalOverflow() {
        assertThrows(IllegalArgumentException::class.java) {
            PlannedPaymentUseCases.paymentsInRange(emptyList(), january31, january31.minusDays(1))
        }
        assertThrows(ArithmeticException::class.java) {
            PlannedPaymentUseCases.totalForMonth(listOf(monthly.copy(price = Long.MAX_VALUE), monthly.copy(id = "b")), YearMonth.from(january31))
        }
    }

    private fun returnsNullIfNextOccurrenceIsBeyondLocalDateLimit() {
        val lastMonth = monthly.copy(firstPaymentDate = LocalDate.MAX.minusDays(1))
        assertNull(PlannedPaymentUseCases.nextPayment(lastMonth, LocalDate.MAX))
    }
}
