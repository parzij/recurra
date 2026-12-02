package com.parzij.recurra.data.remote

import com.google.firebase.Timestamp

internal data class SubscriptionDto(
    val title: String,
    val price: Long,
    val periodMonths: Long,
    val firstPaymentDate: String,
    val status: String,
    val createdAt: Timestamp?,
    val updatedAt: Timestamp?,
)
