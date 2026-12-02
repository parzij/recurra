package com.parzij.recurra.domain.model

import java.time.LocalDate

data class PlannedPayment(
    val subscriptionId: String,
    val title: String,
    val amount: Long,
    val date: LocalDate,
) {
    val key: Key get() = Key(subscriptionId, date)

    data class Key(val subscriptionId: String, val date: LocalDate)
}
