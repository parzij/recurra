package com.parzij.recurra.domain.usecase.subscription

import com.parzij.recurra.domain.model.BillingPeriod
import com.parzij.recurra.domain.model.Subscription
import com.parzij.recurra.domain.model.SubscriptionStatus
import com.parzij.recurra.domain.model.valueOrThrow
import com.parzij.recurra.domain.repository.SubscriptionRepository
import java.time.LocalDate

class SubscriptionUseCases(private val repository: SubscriptionRepository) {
    fun observeSubscriptions(expectedUserId: String? = null) = repository.observeSubscriptions(expectedUserId)

    suspend fun getSubscription(id: String) = repository.getSubscription(id)

    suspend fun createSubscription(
        title: String,
        price: String,
        firstPaymentDate: LocalDate?,
        billingPeriod: BillingPeriod?,
    ): Subscription =
        repository.createSubscription(
            SubscriptionValidation.validate(title, price, firstPaymentDate, billingPeriod).valueOrThrow(),
        )

    suspend fun updateSubscription(
        id: String,
        title: String,
        price: String,
        firstPaymentDate: LocalDate?,
        billingPeriod: BillingPeriod?,
    ) = repository.updateSubscription(
        id,
        SubscriptionValidation.validate(title, price, firstPaymentDate, billingPeriod).valueOrThrow(),
    )

    suspend fun deleteSubscription(id: String) = repository.deleteSubscription(id)

    suspend fun pauseSubscription(id: String) = repository.updateStatus(id, SubscriptionStatus.PAUSED)

    suspend fun resumeSubscription(id: String) = repository.updateStatus(id, SubscriptionStatus.ACTIVE)
}
