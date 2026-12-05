package com.parzij.recurra.data.mapper

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.parzij.recurra.domain.model.RepositoryError
import com.parzij.recurra.domain.model.RepositoryException
import com.parzij.recurra.domain.model.BillingPeriod
import com.parzij.recurra.domain.model.Subscription
import com.parzij.recurra.domain.model.SubscriptionDetails
import com.parzij.recurra.domain.model.SubscriptionStatus
import com.parzij.recurra.domain.model.User
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class FirestoreMapperTest {
    private val date = LocalDate.of(2028, 2, 29)
    private val timestamp = Timestamp(1, 0)
    private val userFields = mapOf(
        "name" to "Mira",
        "email" to "mira@example.com",
        "createdAt" to timestamp,
        "updatedAt" to timestamp,
    )
    private val subscriptionFields = mapOf(
        "title" to "Music",
        "price" to Long.MAX_VALUE,
        "periodMonths" to 3L,
        "firstPaymentDate" to "2028-02-29",
        "status" to "ACTIVE",
        "createdAt" to timestamp,
        "updatedAt" to timestamp,
    )

    @Test
    fun mapsUserUsingDocumentIdAndWritesOnlyProfileFields() {
        val user = userFields.toUserDto(pendingWrites = false).toDomain("user-id")
        assertEquals(User("user-id", "Mira", "mira@example.com"), user)

        val fields = user.toFirestoreCreateFields()
        assertEquals(userFields.keys, fields.keys)
        assertEquals(user.name, fields["name"])
        assertEquals(user.email, fields["email"])
        assertServerTimestamps(fields, "createdAt", "updatedAt")
    }

    @Test
    fun mapsEveryPeriodAndStatusWithExactLongPriceAndCalendarDate() {
        for (period in BillingPeriod.entries) {
            for (status in SubscriptionStatus.entries) {
                val fields = subscriptionFields + mapOf(
                    "periodMonths" to period.months.toLong(),
                    "status" to status.name,
                )
                assertEquals(
                    Subscription("sub-id", "Music", Long.MAX_VALUE, period, date, status, Instant.ofEpochSecond(1)),
                    fields.toSubscriptionDto(pendingWrites = false).toDomain("sub-id"),
                )
            }
        }
    }

    @Test
    fun writesOnlyAgreedFieldsForCreateEditAndStatus() {
        val details = SubscriptionDetails("Music", 299L, BillingPeriod.QUARTER, date)
        val edit = details.toFirestoreUpdateFields()
        assertEquals(setOf("title", "price", "periodMonths", "firstPaymentDate", "updatedAt"), edit.keys)
        assertEquals("Music", edit["title"])
        assertEquals(299L, edit["price"])
        assertEquals(3L, edit["periodMonths"])
        assertEquals("2028-02-29", edit["firstPaymentDate"])
        assertServerTimestamps(edit, "updatedAt")

        for (price in listOf(0L, 299L, Long.MAX_VALUE)) {
            val encoded = details.copy(price = price).toFirestoreUpdateFields().getValue("price")
            assertEquals(price, encoded)
            val decoded = (subscriptionFields + ("price" to encoded)).toSubscriptionDto(false).toDomain("sub-id")
            assertEquals(price, decoded.price)
        }

        val create = edit.withSubscriptionCreateFields()
        assertEquals(subscriptionFields.keys, create.keys)
        assertEquals("ACTIVE", create["status"])
        assertServerTimestamps(create, "createdAt", "updatedAt")

        val pause = SubscriptionStatus.PAUSED.toFirestoreStatusFields()
        assertEquals(setOf("status", "updatedAt"), pause.keys)
        assertEquals("PAUSED", pause["status"])
        assertServerTimestamps(pause, "updatedAt")
    }

    private fun rejectsInvalidDatesAndUnrepresentableWriteDates() {
        for (invalidDate in listOf("2027-02-29", "2028-04-31", "2028-2-29", "2028-02-29T00:00", "+10000-01-01")) {
            assertInvalidField("firstPaymentDate") {
                (subscriptionFields + ("firstPaymentDate" to invalidDate))
                    .toSubscriptionDto(pendingWrites = false).toDomain("sub-id")
            }
        }
        assertInvalidField("firstPaymentDate") {
            SubscriptionDetails("Music", 1L, BillingPeriod.MONTH, LocalDate.MAX).toFirestoreUpdateFields()
        }
    }

    @Test
    fun rejectsUnknownStatusesPeriodsAndMalformedPrices() {
        rejectsInvalidDatesAndUnrepresentableWriteDates()
        val invalidValues = listOf(
            "status" to "paused",
            "periodMonths" to 2L,
            "periodMonths" to 3.0,
            "price" to 99.50,
            "price" to mapOf("amount" to 99L),
            "price" to -1L,
            "price" to 299.0,
            "price" to "299",
        )
        for ((key, value) in invalidValues) {
            assertInvalidField(key) {
                (subscriptionFields + (key to value)).toSubscriptionDto(pendingWrites = false).toDomain("sub-id")
            }
        }
        assertInvalidField("price") {
            SubscriptionDetails("Music", -1L, BillingPeriod.MONTH, date).toFirestoreUpdateFields()
        }
    }

    @Test
    fun missingFieldsAndBlankRequiredValuesFailExplicitly() {
        allowsUnresolvedTimestampsOnlyForPendingWrites()
        for (key in userFields.keys) {
            assertInvalidField(key) { (userFields - key).toUserDto(pendingWrites = false) }
        }
        for (key in subscriptionFields.keys) {
            assertInvalidField(key) { (subscriptionFields - key).toSubscriptionDto(pendingWrites = false) }
        }
        assertInvalidField("name") {
            (userFields + ("name" to " ")).toUserDto(pendingWrites = false).toDomain("user-id")
        }
        assertInvalidField("title") {
            (subscriptionFields + ("title" to " ")).toSubscriptionDto(pendingWrites = false).toDomain("sub-id")
        }
    }

    private fun allowsUnresolvedTimestampsOnlyForPendingWrites() {
        val user = (userFields + ("updatedAt" to null)).toUserDto(pendingWrites = true)
        val subscription = (subscriptionFields - "createdAt").toSubscriptionDto(pendingWrites = true)
        assertNull(user.updatedAt)
        assertNull(subscription.createdAt)
        assertInvalidField("updatedAt") {
            (userFields + ("updatedAt" to "yesterday")).toUserDto(pendingWrites = true)
        }
        assertInvalidField("price") { (subscriptionFields - "price").toSubscriptionDto(pendingWrites = true) }
    }

    private fun assertServerTimestamps(fields: Map<String, Any>, vararg keys: String) {
        for (key in keys) assertSame(FieldValue.serverTimestamp(), fields[key])
    }

    private fun assertInvalidField(field: String, action: () -> Unit) {
        val error = assertThrows(RepositoryException::class.java) { action() }
        assertEquals(RepositoryError.INVALID_DOCUMENT, error.reason)
        assertEquals("Invalid Firestore field: $field", error.message)
    }
}
