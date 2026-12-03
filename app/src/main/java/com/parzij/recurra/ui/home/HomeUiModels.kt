package com.parzij.recurra.ui.home

import com.parzij.recurra.ui.subscriptions.BillingPeriod
import java.time.LocalDate

data class SubscriptionUi(
    val id: String,
    val name: String,
    val price: String,
    val initial: String,
    val billingPeriod: BillingPeriod = BillingPeriod.MONTH,
    val status: SubscriptionStatus = SubscriptionStatus.ACTIVE,
    val billingDate: LocalDate? = null,
)

enum class SubscriptionSortOrder {
    OLDEST_FIRST,
    NEWEST_FIRST,
    NEXT_PAYMENT,
}

enum class SubscriptionStatus {
    ACTIVE,
    PAUSED,
}

data class HomeStatisticsUi(val monthlyExpenses: String, val yearlyExpenses: String)

data class NextPaymentUi(val description: String, val price: String, val subscriptionId: String)
