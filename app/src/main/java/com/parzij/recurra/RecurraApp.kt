package com.parzij.recurra

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.viewModel
import com.parzij.recurra.di.AppContainer
import com.parzij.recurra.notification.ReminderDestination
import com.parzij.recurra.di.RecurraViewModelFactory
import com.parzij.recurra.ui.auth.AuthFlow
import com.parzij.recurra.ui.auth.AuthViewModel

@Composable
fun RecurraApp(
    container: AppContainer,
    reminder: ReminderDestination? = null,
    onReminderHandled: () -> Unit = {},
) {
    val factory = remember(container) { RecurraViewModelFactory(container) }
    val auth: AuthViewModel = viewModel(factory = factory.auth)
    AuthFlow(auth, factory, reminder, onReminderHandled)
}
