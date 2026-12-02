package com.parzij.recurra.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.parzij.recurra.domain.model.BillingPeriod
import com.parzij.recurra.domain.model.Subscription
import com.parzij.recurra.domain.model.SubscriptionStatus
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

internal interface ReminderLedger {
    suspend fun selectOwner(uid: String?): Boolean
    suspend fun cached(uid: String): List<Subscription>?
    suspend fun clearCache(uid: String)
    suspend fun remember(uid: String, subscriptions: List<Subscription>)
    suspend fun invalidate(uid: String, subscriptionId: String)
    suspend fun delivered(uid: String, key: String): Boolean
    suspend fun markDelivered(uid: String, key: String, paymentDate: LocalDate)
    suspend fun prune(uid: String, today: LocalDate)
}

internal class ReminderStore(private val preferences: DataStore<Preferences>) : ReminderLedger {
    private val owner = stringPreferencesKey("reminder_owner")
    private val snapshot = stringPreferencesKey("confirmed_reminder_subscriptions")
    private val history = stringSetPreferencesKey("delivered_reminders")

    override suspend fun selectOwner(uid: String?): Boolean {
        var changed = false
        preferences.edit {
            if (it[owner] != uid) {
                changed = true
                if (uid == null) it.remove(owner) else it[owner] = uid
                it.remove(snapshot)
            }
        }
        return changed
    }

    override suspend fun cached(uid: String): List<Subscription>? {
        val values = preferences.data.first()
        return values[snapshot]?.takeIf { values[owner] == uid }?.let(::decode)
    }

    override suspend fun clearCache(uid: String) {
        preferences.edit { if (it[owner] == uid) it.remove(snapshot) }
    }

    override suspend fun remember(uid: String, subscriptions: List<Subscription>) {
        preferences.edit { if (it[owner] == uid) it[snapshot] = encode(subscriptions) }
    }

    override suspend fun invalidate(uid: String, subscriptionId: String) {
        preferences.edit { values ->
            if (values[owner] == uid) {
                values[snapshot]?.let { previous ->
                    values[snapshot] = encode(decode(previous).filterNot { it.id == subscriptionId })
                }
            }
        }
    }

    override suspend fun delivered(uid: String, key: String): Boolean {
        val values = preferences.data.first()
        return values[owner] == uid && values[history].orEmpty().any { it.substringAfter('|') == key }
    }

    override suspend fun markDelivered(uid: String, key: String, paymentDate: LocalDate) {
        preferences.edit {
            if (it[owner] == uid) it[history] = it[history].orEmpty() + "$paymentDate|$key"
        }
    }

    override suspend fun prune(uid: String, today: LocalDate) {
        preferences.edit {
            if (it[owner] == uid) {
                it[history] = it[history].orEmpty().filterTo(mutableSetOf()) { entry ->
                    entry.substringBefore('|') >= today.minusDays(7).toString()
                }
            }
        }
    }

    private fun encode(subscriptions: List<Subscription>): String = JSONArray().apply {
        subscriptions.filter { it.status == SubscriptionStatus.ACTIVE }.forEach { subscription ->
            put(JSONObject().apply {
                put("id", subscription.id)
                put("title", subscription.title)
                put("price", subscription.price)
                put("firstDate", subscription.firstPaymentDate.toString())
                put("period", subscription.billingPeriod.name)
            })
        }
    }.toString()

    private fun decode(value: String): List<Subscription> = JSONArray(value).let { array ->
        List(array.length()) { index ->
            val item = array.getJSONObject(index)
            Subscription(
                item.getString("id"), item.getString("title"), item.getLong("price"),
                BillingPeriod.valueOf(item.getString("period")), LocalDate.parse(item.getString("firstDate")),
                SubscriptionStatus.ACTIVE,
            )
        }
    }
}
