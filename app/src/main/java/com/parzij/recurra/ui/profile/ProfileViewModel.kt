package com.parzij.recurra.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parzij.recurra.ui.session.SessionSubscriptions
import com.parzij.recurra.ui.session.UiError
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class ProfileUiState(
    val userName: String = "",
    val email: String = "",
    val subscriptionCount: Int? = null,
    val loading: Boolean = true,
    val error: UiError? = null,
)

class ProfileViewModel(private val session: SessionSubscriptions) : ViewModel() {
    val uiState = session.screenData.map { data ->
        ProfileUiState(
            userName = data.user?.name.orEmpty(),
            email = data.user?.email.orEmpty(),
            subscriptionCount = data.subscriptions?.size,
            loading = data.loading,
            error = data.error,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ProfileUiState())

    fun retry() = session.retry()
}
