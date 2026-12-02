package com.parzij.recurra.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.parzij.recurra.domain.model.ReminderType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class ReminderSettings(
    val enabled: Boolean = false,
    val threeDays: Boolean = true,
    val oneDay: Boolean = true,
) {
    fun allows(type: ReminderType) = enabled && when (type) {
        ReminderType.THREE_DAYS -> threeDays
        ReminderType.ONE_DAY -> oneDay
    }
}

class NotificationSettingsStore(private val preferences: DataStore<Preferences>) {
    fun observe(uid: String): Flow<ReminderSettings> = preferences.data.map { values ->
        ReminderSettings(
            values[key(uid, "enabled")] ?: false,
            values[key(uid, "three_days")] ?: true,
            values[key(uid, "one_day")] ?: true,
        )
    }.distinctUntilChanged()

    internal suspend fun read(uid: String) = observe(uid).first()

    internal suspend fun update(uid: String, settings: ReminderSettings) {
        preferences.edit {
            it[key(uid, "enabled")] = settings.enabled
            it[key(uid, "three_days")] = settings.threeDays
            it[key(uid, "one_day")] = settings.oneDay
        }
    }

    private fun key(uid: String, field: String) = booleanPreferencesKey("settings:$uid:$field")
}
