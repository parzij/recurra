package com.parzij.recurra.domain.repository

import com.parzij.recurra.domain.model.RepositoryError
import com.parzij.recurra.domain.model.RepositoryException
import com.parzij.recurra.domain.model.Subscription
import com.parzij.recurra.domain.model.SubscriptionDetails
import com.parzij.recurra.domain.model.SubscriptionStatus
import kotlinx.coroutines.flow.Flow

interface SubscriptionRepository {
    suspend fun getConfirmedSubscriptions(expectedUserId: String): List<Subscription> =
        throw RepositoryException(RepositoryError.SERVICE_FAILURE)

    fun observeSubscriptions(expectedUserId: String? = null): Flow<List<Subscription>>
    suspend fun getSubscription(id: String): Subscription?
    suspend fun createSubscription(details: SubscriptionDetails): Subscription
    suspend fun updateSubscription(id: String, details: SubscriptionDetails)
    suspend fun deleteSubscription(id: String)
    suspend fun updateStatus(id: String, status: SubscriptionStatus)
}

class PendingSubscriptionWritesException : IllegalStateException()
