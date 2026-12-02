package com.parzij.recurra.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parzij.recurra.data.local.ReminderSettings
import com.parzij.recurra.notification.ReminderRuntime
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ReminderSettingsUiState(
    val settings: ReminderSettings? = null,
    val systemAvailable: Boolean = false,
    val saving: Boolean = false,
    val error: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class ReminderSettingsViewModel(
    private val uid: String,
    private val runtime: ReminderRuntime,
) : ViewModel() {
    private val available = MutableStateFlow(runtime.available())
    private val saving = MutableStateFlow(false)
    private val error = MutableStateFlow(false)
    private val reloads = MutableStateFlow(0)
    private val settings = reloads.flatMapLatest {
        runtime.settings.observe(uid)
            .map<ReminderSettings, ReminderSettings?> { it }
            .onStart { emit(null) }
            .catch { failure ->
                if (failure !is IOException) throw failure
                error.value = true
            }
    }
    val uiState = combine(settings, available, saving, error, ::ReminderSettingsUiState)
        .stateIn(viewModelScope, SharingStarted.Eagerly, ReminderSettingsUiState())

    fun refreshAvailability() {
        available.value = runtime.available()
    }

    fun retry() {
        error.value = false
        reloads.value++
    }

    fun enabled(value: Boolean) = update { it.copy(enabled = value) }
    fun threeDays(value: Boolean) = update { it.copy(threeDays = value) }
    fun oneDay(value: Boolean) = update { it.copy(oneDay = value) }

    private fun update(transform: (ReminderSettings) -> ReminderSettings) {
        if (!saving.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            try {
                error.value = false
                runtime.update(uid, transform)
            } catch (_: IOException) {
                error.value = true
            } finally {
                saving.value = false
                refreshAvailability()
            }
        }
    }
}
