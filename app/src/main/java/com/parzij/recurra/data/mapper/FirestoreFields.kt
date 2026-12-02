package com.parzij.recurra.data.mapper

import com.google.firebase.Timestamp
import com.parzij.recurra.domain.model.RepositoryError
import com.parzij.recurra.domain.model.RepositoryException

internal inline fun <reified T : Any> Map<String, Any?>.required(field: String): T =
    this[field] as? T ?: invalidField(field)

internal fun Map<String, Any?>.timestamp(field: String, pendingWrites: Boolean): Timestamp? {
    if (pendingWrites && this[field] == null) return null
    return required<Timestamp>(field)
}

internal fun invalidField(field: String): Nothing =
    throw RepositoryException(RepositoryError.INVALID_DOCUMENT, "Invalid Firestore field: $field")
