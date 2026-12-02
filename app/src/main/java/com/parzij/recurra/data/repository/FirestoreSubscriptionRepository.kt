package com.parzij.recurra.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import com.parzij.recurra.data.mapper.toDomain
import com.parzij.recurra.data.mapper.toFirestoreStatusFields
import com.parzij.recurra.data.mapper.toFirestoreUpdateFields
import com.parzij.recurra.data.mapper.toSubscriptionDto
import com.parzij.recurra.data.mapper.withSubscriptionCreateFields
import com.parzij.recurra.domain.model.RepositoryError
import com.parzij.recurra.domain.model.RepositoryException
import com.parzij.recurra.domain.model.Subscription
import com.parzij.recurra.domain.model.SubscriptionDetails
import com.parzij.recurra.domain.model.SubscriptionStatus
import com.parzij.recurra.domain.repository.PendingSubscriptionWritesException
import com.parzij.recurra.domain.repository.SubscriptionRepository
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.Flow

class FirestoreSubscriptionRepository(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    private val beforeMutation: suspend (String, String, Boolean) -> Unit = { _, _, _ -> },
    private val afterMutation: (String) -> Unit = {},
) : SubscriptionRepository {
    private val activeMutations = AtomicInteger()
    private val mutationRevision = AtomicLong()

    override suspend fun getConfirmedSubscriptions(expectedUserId: String): List<Subscription> {
        auth.requireSameUser(expectedUserId)
        if (activeMutations.get() != 0) throw PendingSubscriptionWritesException()
        val revision = mutationRevision.get()
        firestore.waitForPendingWrites().awaitFirebase()
        auth.requireSameUser(expectedUserId)
        val snapshot = subscriptions(expectedUserId).get(Source.SERVER).awaitFirebase()
        auth.requireSameUser(expectedUserId)
        if (snapshot.metadata.isFromCache) throw RepositoryException(RepositoryError.NETWORK_UNAVAILABLE)
        if (snapshot.metadata.hasPendingWrites() || snapshot.documents.any { it.metadata.hasPendingWrites() } ||
            revision != mutationRevision.get() || activeMutations.get() != 0
        ) throw PendingSubscriptionWritesException()
        return snapshot.documents.map {
            it.toSubscription() ?: throw RepositoryException(RepositoryError.INVALID_DOCUMENT)
        }
    }

    override fun observeSubscriptions(expectedUserId: String?): Flow<List<Subscription>> =
        auth.observeInSession(expectedUserId) { uid ->
            val collection = subscriptions(uid)
            auth.snapshotFlow<QuerySnapshot, List<Subscription>>(
                uid,
                { callback ->
                    collection.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error -> callback(snapshot, error) }
                },
                { snapshot -> !snapshot.isEmpty || !snapshot.metadata.isFromCache || snapshot.metadata.hasPendingWrites() },
                { snapshot ->
                    snapshot.documents.map {
                        it.toSubscription() ?: throw RepositoryException(RepositoryError.INVALID_DOCUMENT)
                    }
                },
            )
        }

    override suspend fun getSubscription(id: String): Subscription? {
        val uid = auth.requireUser().uid
        val snapshot = subscription(uid, id).get(Source.SERVER).awaitFirebase()
        auth.requireSameUser(uid)
        return snapshot.toSubscription()
    }

    override suspend fun createSubscription(details: SubscriptionDetails): Subscription {
        val uid = auth.requireUser().uid
        val reference = subscriptions(uid).document()
        val fields = details.toFirestoreUpdateFields().withSubscriptionCreateFields()
        mutate(uid, reference.id) { reference.set(fields).awaitFirebase() }
        return Subscription(
            reference.id, details.title, details.price, details.billingPeriod,
            details.firstPaymentDate, SubscriptionStatus.ACTIVE,
        )
    }

    override suspend fun updateSubscription(id: String, details: SubscriptionDetails) {
        val uid = auth.requireUser().uid
        val reference = subscription(uid, id)
        val fields = details.toFirestoreUpdateFields()
        mutate(uid, id) { reference.update(fields).awaitFirebase() }
    }

    override suspend fun deleteSubscription(id: String) {
        val uid = auth.requireUser().uid
        val reference = subscription(uid, id)
        mutate(uid, id, removeShown = true) { reference.delete().awaitFirebase() }
    }

    override suspend fun updateStatus(id: String, status: SubscriptionStatus) {
        val uid = auth.requireUser().uid
        val reference = subscription(uid, id)
        mutate(uid, id, removeShown = status == SubscriptionStatus.PAUSED) {
            reference.update(status.toFirestoreStatusFields()).awaitFirebase()
        }
    }

    private suspend fun mutate(
        uid: String,
        id: String,
        removeShown: Boolean = false,
        write: suspend () -> Unit,
    ) {
        activeMutations.incrementAndGet()
        mutationRevision.incrementAndGet()
        try {
            beforeMutation(uid, id, removeShown)
            auth.requireSameUser(uid)
            write()
            auth.requireSameUser(uid)
        } finally {
            activeMutations.decrementAndGet()
        }
        afterMutation(uid)
    }

    private fun subscriptions(uid: String) =
        firestore.collection("users").document(uid).collection("subscriptions")

    private fun subscription(uid: String, id: String): DocumentReference {
        require(id.isNotBlank() && '/' !in id && id != "." && id != "..")
        return subscriptions(uid).document(id)
    }

    private fun DocumentSnapshot.toSubscription(): Subscription? =
        data?.toSubscriptionDto(metadata.hasPendingWrites())?.toDomain(id)
}
