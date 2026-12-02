package com.parzij.recurra.domain.usecase.notification

import com.parzij.recurra.domain.model.ReminderType
import com.parzij.recurra.domain.model.Subscription
import com.parzij.recurra.domain.model.SubscriptionReminder
import com.parzij.recurra.domain.usecase.payment.PlannedPaymentUseCases
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class GetUpcomingRemindersUseCase(private val payments: PlannedPaymentUseCases = PlannedPaymentUseCases) {
    operator fun invoke(subscriptions: List<Subscription>, today: LocalDate): List<SubscriptionReminder> =
        subscriptions.mapNotNull { subscription ->
            val payment = payments.nextPayment(subscription, today) ?: return@mapNotNull null
            val days = ChronoUnit.DAYS.between(today, payment.date)
            val type = when (days) {
                2L, 3L -> ReminderType.THREE_DAYS
                1L -> ReminderType.ONE_DAY
                else -> return@mapNotNull null
            }
            SubscriptionReminder(subscription.id, subscription.title, subscription.price, payment.date, type, days.toInt())
        }
}
