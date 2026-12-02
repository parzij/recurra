package com.parzij.recurra.data.remote

import com.google.firebase.Timestamp

internal data class UserDto(
    val name: String,
    val email: String,
    val createdAt: Timestamp?,
    val updatedAt: Timestamp?,
)
