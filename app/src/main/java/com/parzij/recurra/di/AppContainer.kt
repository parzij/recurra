package com.parzij.recurra.di

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.parzij.recurra.domain.usecase.notification.GetUpcomingRemindersUseCase
import com.parzij.recurra.notification.ReminderRuntime
import com.google.firebase.firestore.FirebaseFirestore
import com.parzij.recurra.data.repository.FirebaseAuthRepository
import com.parzij.recurra.data.repository.FirestoreSubscriptionRepository
import com.parzij.recurra.data.repository.FirestoreUserRepository
import com.parzij.recurra.domain.repository.AuthRepository
import com.parzij.recurra.domain.repository.SubscriptionRepository
import com.parzij.recurra.domain.repository.UserRepository
import com.parzij.recurra.domain.usecase.auth.AuthUseCases
import com.parzij.recurra.domain.usecase.auth.ProfileUseCases
import com.parzij.recurra.domain.usecase.payment.PlannedPaymentUseCases
import com.parzij.recurra.domain.usecase.statistics.CalculateExpenseSummary
import com.parzij.recurra.domain.usecase.subscription.SubscriptionUseCases

class AppContainer(
    authProvider: () -> FirebaseAuth = { FirebaseAuth.getInstance() },
    firestoreProvider: () -> FirebaseFirestore = { FirebaseFirestore.getInstance() },
    authRepository: AuthRepository? = null,
    userRepository: UserRepository? = null,
    subscriptionRepository: SubscriptionRepository? = null,
    reminderContext: Context? = null,
    scheduleReminderWork: Boolean = true,
    reminderStorageName: String = "recurra-reminders",
) {
    val firebaseAuth by lazy(authProvider)
    val firestore by lazy(firestoreProvider)

    private val underlyingAuth by lazy { authRepository ?: FirebaseAuthRepository(firebaseAuth) }
    val authRepository: AuthRepository by lazy {
        val auth = underlyingAuth
        if (reminderContext == null) auth else object : AuthRepository by auth {
            override suspend fun signOut() {
                val runtime = reminders
                if (runtime == null) auth.signOut() else runtime.signOut(auth::signOut)
            }
        }
    }
    val userRepository: UserRepository by lazy {
        userRepository ?: FirestoreUserRepository(firebaseAuth, firestore)
    }
    val subscriptionRepository: SubscriptionRepository by lazy {
        subscriptionRepository ?: FirestoreSubscriptionRepository(
            firebaseAuth, firestore,
            beforeMutation = { uid, id, remove -> reminders?.check?.invalidate(uid, id, remove) },
            afterMutation = { uid -> reminders?.subscriptionConfirmed(uid) },
        )
    }

    val reminders by lazy {
        reminderContext?.applicationContext?.let {
            ReminderRuntime(
                it, underlyingAuth, this.subscriptionRepository,
                GetUpcomingRemindersUseCase(), scheduleReminderWork, reminderStorageName,
            )
        }
    }

    val authUseCases by lazy { AuthUseCases(this.authRepository) }
    val profileUseCases by lazy { ProfileUseCases(this.userRepository) }
    val subscriptionUseCases by lazy { SubscriptionUseCases(this.subscriptionRepository) }
    val plannedPaymentUseCases = PlannedPaymentUseCases
    val calculateExpenseSummary = CalculateExpenseSummary
}
