package com.parzij.recurra.domain.usecase.statistics

import com.parzij.recurra.domain.model.ExpenseSummary
import com.parzij.recurra.domain.model.Subscription
import com.parzij.recurra.domain.model.SubscriptionStatus
import java.math.BigDecimal
import java.math.RoundingMode

object CalculateExpenseSummary {
    operator fun invoke(subscriptions: Iterable<Subscription>): ExpenseSummary {
        var yearly = 0L
        var activeCount = 0
        var totalCount = 0
        for (subscription in subscriptions) {
            totalCount++
            if (subscription.status != SubscriptionStatus.ACTIVE) continue

            activeCount++
            val paymentsPerYear = 12L / subscription.billingPeriod.months
            yearly = Math.addExact(yearly, Math.multiplyExact(subscription.price, paymentsPerYear))
        }

        val monthly = BigDecimal.valueOf(yearly)
            .divide(BigDecimal.valueOf(12L), 0, RoundingMode.HALF_UP)
            .longValueExact()
        return ExpenseSummary(monthly, yearly, activeCount, totalCount)
    }
}
