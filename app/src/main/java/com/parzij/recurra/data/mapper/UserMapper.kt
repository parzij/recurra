package com.parzij.recurra.data.mapper

import com.google.firebase.firestore.FieldValue
import com.parzij.recurra.data.remote.UserDto
import com.parzij.recurra.domain.model.User

internal fun Map<String, Any?>.toUserDto(pendingWrites: Boolean): UserDto =
    UserDto(
        name = required("name"),
        email = required("email"),
        createdAt = timestamp("createdAt", pendingWrites),
        updatedAt = timestamp("updatedAt", pendingWrites),
    )

internal fun UserDto.toDomain(id: String): User =
    User(
        id = id,
        name = name.takeUnless(String::isBlank) ?: invalidField("name"),
        email = email.takeUnless(String::isBlank) ?: invalidField("email"),
    )

internal fun User.toFirestoreCreateFields(): Map<String, Any> =
    mapOf(
        "name" to name,
        "email" to email,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )
