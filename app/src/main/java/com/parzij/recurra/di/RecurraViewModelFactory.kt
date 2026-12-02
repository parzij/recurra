package com.parzij.recurra.di

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.parzij.recurra.ui.auth.AuthViewModel
import com.parzij.recurra.ui.home.HomeViewModel
import com.parzij.recurra.ui.payments.PaymentsViewModel
import com.parzij.recurra.ui.profile.ProfileViewModel
import com.parzij.recurra.ui.profile.ReminderSettingsViewModel
import com.parzij.recurra.ui.session.SessionSubscriptions
import com.parzij.recurra.ui.subscriptions.CreateSubscriptionViewModel
import com.parzij.recurra.ui.subscriptions.EditSubscriptionViewModel
import java.time.LocalDate

class RecurraViewModelFactory(
    private val container: AppContainer,
    private val today: () -> LocalDate = LocalDate::now,
) {
    internal val reminders get() = container.reminders

    internal suspend fun canOpenSubscription(id: String): Boolean =
        container.subscriptionUseCases.getSubscription(id)?.id == id

    val auth: ViewModelProvider.Factory = viewModelFactory {
        initializer { AuthViewModel(container.authUseCases, container.profileUseCases, container.subscriptionUseCases) }
    }

    internal fun screens(session: SessionSubscriptions, userId: String): ViewModelProvider.Factory =
        viewModelFactory {
            initializer {
                HomeViewModel(session, today, container.calculateExpenseSummary, container.plannedPaymentUseCases)
            }
            initializer { PaymentsViewModel(session, today, container.plannedPaymentUseCases) }
            initializer { ProfileViewModel(session) }
            initializer { ReminderSettingsViewModel(userId, checkNotNull(reminders)) }
            initializer { CreateSubscriptionViewModel(container.subscriptionUseCases, session) }
        }

    internal fun editor(session: SessionSubscriptions, subscriptionId: String): ViewModelProvider.Factory =
        viewModelFactory {
            initializer {
                EditSubscriptionViewModel(subscriptionId, container.subscriptionUseCases, session)
            }
        }
}
