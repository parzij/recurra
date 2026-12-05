package com.parzij.recurra.data.mapper

import com.google.firebase.firestore.FieldValue
import com.parzij.recurra.data.remote.SubscriptionDto
import com.parzij.recurra.domain.model.BillingPeriod
import com.parzij.recurra.domain.model.Subscription
import com.parzij.recurra.domain.model.SubscriptionDetails
import com.parzij.recurra.domain.model.SubscriptionStatus
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException

private val calendarDatePattern = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")

internal fun Map<String, Any?>.toSubscriptionDto(pendingWrites: Boolean): SubscriptionDto =
    SubscriptionDto(
        title = required("title"),
        price = required("price"),
        periodMonths = required("periodMonths"),
        firstPaymentDate = required("firstPaymentDate"),
        status = required("status"),
        createdAt = timestamp("createdAt", pendingWrites),
        updatedAt = timestamp("updatedAt", pendingWrites),
    )

internal fun SubscriptionDto.toDomain(id: String): Subscription =
    Subscription(
        id = id,
        title = title.takeUnless(String::isBlank) ?: invalidField("title"),
        price = price.takeIf { it >= 0 } ?: invalidField("price"),
        billingPeriod = BillingPeriod.entries.firstOrNull { it.months.toLong() == periodMonths }
            ?: invalidField("periodMonths"),
        firstPaymentDate = parseCalendarDate(firstPaymentDate),
        createdAt = createdAt?.let { Instant.ofEpochSecond(it.seconds, it.nanoseconds.toLong()) },
        status = SubscriptionStatus.entries.firstOrNull { it.name == status } ?: invalidField("status"),
    )

internal fun SubscriptionDetails.toFirestoreUpdateFields(): Map<String, Any> =
    mapOf(
        "title" to (title.takeUnless(String::isBlank) ?: invalidField("title")),
        "price" to (price.takeIf { it >= 0 } ?: invalidField("price")),
        "periodMonths" to billingPeriod.months.toLong(),
        "firstPaymentDate" to firstPaymentDate.toString().also {
            if (!calendarDatePattern.matches(it)) invalidField("firstPaymentDate")
        },
        "updatedAt" to FieldValue.serverTimestamp(),
    )

internal fun Map<String, Any>.withSubscriptionCreateFields(): Map<String, Any> =
    this + mapOf(
        "status" to SubscriptionStatus.ACTIVE.name,
        "createdAt" to FieldValue.serverTimestamp(),
    )

internal fun SubscriptionStatus.toFirestoreStatusFields(): Map<String, Any> =
    mapOf("status" to name, "updatedAt" to FieldValue.serverTimestamp())

private fun parseCalendarDate(value: String): LocalDate {
    if (!calendarDatePattern.matches(value)) invalidField("firstPaymentDate")
    return try {
        LocalDate.parse(value)
    } catch (_: DateTimeParseException) {
        invalidField("firstPaymentDate")
    }
}
