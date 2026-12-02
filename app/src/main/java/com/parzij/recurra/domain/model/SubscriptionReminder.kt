package com.parzij.recurra.domain.model

import java.time.LocalDate

enum class ReminderType { THREE_DAYS, ONE_DAY }

data class SubscriptionReminder(
    val subscriptionId: String,
    val title: String,
    val price: Long,
    val paymentDate: LocalDate,
    val type: ReminderType,
    val daysUntilPayment: Int,
)
