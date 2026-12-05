package com.parzij.recurra.notification

import com.parzij.recurra.domain.model.BillingPeriod
import com.parzij.recurra.domain.model.ReminderType
import com.parzij.recurra.domain.model.Subscription
import com.parzij.recurra.domain.model.SubscriptionStatus
import com.parzij.recurra.domain.usecase.notification.GetUpcomingRemindersUseCase
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class UpcomingRemindersTest {
    private val useCase = GetUpcomingRemindersUseCase()
    private val payment = LocalDate.of(2028, 2, 29)
    private val subscription = Subscription("a", "Service", 299, BillingPeriod.MONTH, payment, SubscriptionStatus.ACTIVE)

    @Test
    fun usesDistinctKeysForThreeDayAndOneDaySlots() {
        val early = useCase(listOf(subscription), payment.minusDays(3)).single()
        val lateEarly = useCase(listOf(subscription), payment.minusDays(2)).single()
        val tomorrow = useCase(listOf(subscription), payment.minusDays(1)).single()
        assertEquals(ReminderType.THREE_DAYS, early.type)
        assertEquals(2, lateEarly.daysUntilPayment)
        assertEquals(reminderTag("owner", early), reminderTag("owner", lateEarly))
        assertEquals(ReminderType.ONE_DAY, tomorrow.type)
        assertNotEquals(reminderTag("owner", early), reminderTag("owner", tomorrow))
        assertNotEquals(reminderTag("another", early), reminderTag("owner", early))
        assertEquals(299L, tomorrow.price)
    }

    @Test
    fun skipsIrrelevantDatesPassedPaymentsAndEmptyInput() {
        for (day in listOf(payment.minusDays(4), payment, payment.plusDays(1))) {
            assertTrue(useCase(listOf(subscription), day).isEmpty())
        }
        assertTrue(useCase(emptyList(), payment.minusDays(1)).isEmpty())
    }

    @Test
    fun preservesAnchorAcrossPeriodsEndOfMonthAndLeapYears() {
        val anchor = LocalDate.of(2028, 1, 31)
        val dates = listOf("2028-02-29", "2028-04-30", "2028-07-31", "2029-01-31")
        for ((period, expected) in BillingPeriod.entries.zip(dates.map(LocalDate::parse))) {
            val item = subscription.copy(firstPaymentDate = anchor, billingPeriod = period)
            assertEquals(expected, useCase(listOf(item), expected.minusDays(3)).single().paymentDate)
        }
        val march = LocalDate.of(2028, 3, 31)
        assertEquals(march, useCase(listOf(subscription.copy(firstPaymentDate = anchor)), march.minusDays(1)).single().paymentDate)
    }

    @Test
    fun ignoresPausedAndDeletedAndRecalculatesAfterEditOrResume() {
        val paused = subscription.copy(status = SubscriptionStatus.PAUSED)
        assertTrue(useCase(listOf(paused), payment.minusDays(1)).isEmpty())
        val resumed = paused.copy(status = SubscriptionStatus.ACTIVE)
        assertEquals(payment, useCase(listOf(resumed), payment.minusDays(1)).single().paymentDate)
        val moved = resumed.copy(firstPaymentDate = payment.plusDays(4))
        assertTrue(useCase(listOf(moved), payment.minusDays(1)).isEmpty())
        assertEquals(moved.firstPaymentDate, useCase(listOf(moved), moved.firstPaymentDate.minusDays(1)).single().paymentDate)
        assertTrue(useCase(emptyList(), payment.minusDays(1)).isEmpty())
    }

    @Test
    fun handlesSeveralSubscriptionsForSameDay() {
        val reminders = useCase(listOf(subscription, subscription.copy(id = "b")), payment.minusDays(1))
        assertEquals(listOf("a", "b"), reminders.map { it.subscriptionId })
        assertEquals(2, reminders.map { reminderTag("owner", it) }.toSet().size)
    }
}
