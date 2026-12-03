package com.parzij.recurra.domain.model

import java.time.Instant
import java.time.LocalDate

data class Subscription(
    val id: String,
    val title: String,
    val price: Long,
    val billingPeriod: BillingPeriod,
    val firstPaymentDate: LocalDate,
    val status: SubscriptionStatus,
    val createdAt: Instant? = null,
)

enum class BillingPeriod(val months: Int) {
    MONTH(1),
    QUARTER(3),
    HALF_YEAR(6),
    YEAR(12),
}

enum class SubscriptionStatus {
    ACTIVE,
    PAUSED,
}

data class SubscriptionDetails(
    val title: String,
    val price: Long,
    val billingPeriod: BillingPeriod,
    val firstPaymentDate: LocalDate,
)
