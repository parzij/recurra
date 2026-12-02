package com.parzij.recurra.domain.model

data class ExpenseSummary(
    val averageMonthlyExpenses: Long,
    val projectedYearlyExpenses: Long,
    val activeSubscriptionCount: Int,
    val totalSubscriptionCount: Int,
)
