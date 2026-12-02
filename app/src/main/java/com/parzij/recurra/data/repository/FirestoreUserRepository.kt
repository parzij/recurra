package com.parzij.recurra.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import com.parzij.recurra.data.mapper.toDomain
import com.parzij.recurra.data.mapper.toFirestoreCreateFields
import com.parzij.recurra.data.mapper.toUserDto
import com.parzij.recurra.domain.model.RepositoryError
import com.parzij.recurra.domain.model.RepositoryException
import com.parzij.recurra.domain.model.User
import com.parzij.recurra.domain.repository.UserRepository
import kotlinx.coroutines.flow.Flow

class FirestoreUserRepository(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
) : UserRepository {
    override suspend fun getProfile(): User? {
        val uid = auth.requireUser().uid
        val snapshot = profile(uid).get(Source.DEFAULT).awaitFirebase()
        auth.requireSameUser(uid)
        if (!snapshot.exists() && (snapshot.metadata.isFromCache || snapshot.metadata.hasPendingWrites())) {
            throw RepositoryException(RepositoryError.NETWORK_UNAVAILABLE)
        }
        return snapshot.toUser()
    }

    override fun observeProfile(): Flow<User?> = auth.observeInSession { uid ->
        val reference = profile(uid)
        auth.snapshotFlow<DocumentSnapshot, User?>(
            uid,
            { callback ->
                reference.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error -> callback(snapshot, error) }
            },
            { snapshot -> snapshot.exists() || !snapshot.metadata.isFromCache || snapshot.metadata.hasPendingWrites() },
            { snapshot -> snapshot.toUser() },
        )
    }

    override suspend fun ensureProfile(): User {
        val user = auth.requireUser()
        val uid = user.uid
        val reference = profile(uid)
        val profile = firestore.runTransaction { transaction ->
            auth.requireSameUser(uid)
            transaction.get(reference).toUser() ?: run {
                val name = user.displayName?.takeUnless(String::isBlank)
                val email = user.email?.takeUnless(String::isBlank)
                if (name == null || email == null) {
                    return@runTransaction null
                }
                val newProfile = User(uid, name, email)
                transaction.set(reference, newProfile.toFirestoreCreateFields())
                newProfile
            }
        }.awaitFirebase()
        auth.requireSameUser(uid)
        return profile ?: throw RepositoryException(RepositoryError.PROFILE_IDENTITY_INCOMPLETE)
    }

    private fun profile(uid: String) = firestore.collection("users").document(uid)

    private fun DocumentSnapshot.toUser(): User? =
        data?.toUserDto(metadata.hasPendingWrites())?.toDomain(id)
}
