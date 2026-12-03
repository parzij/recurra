package com.parzij.recurra.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.withResumed
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.parzij.recurra.di.RecurraViewModelFactory
import com.parzij.recurra.notification.ReminderDestination
import com.parzij.recurra.ui.profile.ReminderSettingsSection
import com.parzij.recurra.ui.profile.ReminderSettingsViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import com.parzij.recurra.ui.auth.AuthOperation
import com.parzij.recurra.ui.auth.AuthSessionUi
import com.parzij.recurra.ui.auth.AuthViewModel
import com.parzij.recurra.ui.auth.SessionStatusScreen
import com.parzij.recurra.ui.auth.login.LoginScreen
import com.parzij.recurra.ui.auth.register.RegisterScreen
import com.parzij.recurra.ui.home.HomeScreen
import com.parzij.recurra.ui.home.HomeViewModel
import com.parzij.recurra.ui.payments.PaymentsScreen
import com.parzij.recurra.ui.payments.PaymentsViewModel
import com.parzij.recurra.ui.profile.ProfileScreen
import com.parzij.recurra.ui.profile.ProfileViewModel
import com.parzij.recurra.ui.session.toDomainPeriod
import com.parzij.recurra.ui.subscriptions.CreateSubscriptionScreen
import com.parzij.recurra.ui.subscriptions.CreateSubscriptionViewModel
import com.parzij.recurra.ui.subscriptions.EditSubscriptionBottomSheet
import com.parzij.recurra.ui.subscriptions.EditSubscriptionViewModel
import com.parzij.recurra.ui.subscriptions.SubscriptionSubmission
import com.parzij.recurra.ui.theme.NavigationBarAppearance
import com.parzij.recurra.ui.welcome.WelcomeScreen

private const val NavigationFadeMillis = 180

private object Routes {
    const val Welcome = "welcome"
    const val Register = "register"
    const val Login = "login"
    const val Home = "home"
    const val Payments = "payments"
    const val Profile = "profile"
    const val Add = "add"
}

@Composable
fun RecurraNavHost(
    auth: AuthViewModel,
    phase: AuthSessionUi,
    factory: RecurraViewModelFactory,
    reminder: ReminderDestination?,
    onReminderHandled: () -> Unit,
) {
    val stores: SessionNavigationStore = viewModel()
    if (phase is AuthSessionUi.Ready) {
        val navigation = remember(stores, phase.user.id, phase.sessionId) {
            stores.protectedNavigation(phase)
        }
        key(navigation.key) {
            CompositionLocalProvider(LocalViewModelStoreOwner provides navigation) {
                ProtectedNavHost(auth, factory, navigation, phase, reminder, onReminderHandled)
            }
        }
    } else {
        SideEffect {
            stores.clearProtected(phase is AuthSessionUi.LoadingProfile || phase is AuthSessionUi.NeedsProfile)
        }
        if (phase == AuthSessionUi.SignedOut) {
            AuthNavHost(auth, if (stores.hadAuthenticatedSession) Routes.Login else Routes.Welcome)
        } else {
            SessionStatusScreen(auth)
        }
    }
}

@Composable
private fun AuthNavHost(auth: AuthViewModel, start: String) {
    val controller = rememberNavController()
    NavigationBarAppearance(false)
    fun navigate(route: String) {
        auth.clearFormFeedback()
        controller.navigateAuth(route, start)
    }
    NavHost(
        controller,
        startDestination = start,
        enterTransition = { fadeIn(tween(NavigationFadeMillis)) },
        exitTransition = { fadeOut(tween(NavigationFadeMillis)) },
    ) {
        composable(Routes.Welcome) {
            WelcomeScreen(
                onStartClick = { navigate(Routes.Register) },
                onLoginClick = { navigate(Routes.Login) },
            )
        }
        composable(Routes.Register) {
            val state by auth.uiState.collectAsStateWithLifecycle()
            RegisterScreen(
                onBackClick = { auth.clearFormFeedback(); controller.popBackStack() },
                onLoginClick = { navigate(Routes.Login) },
                onRegisterClick = auth::register,
                state = state,
            )
        }
        composable(Routes.Login) {
            val state by auth.uiState.collectAsStateWithLifecycle()
            LoginScreen(
                onBackClick = {
                    auth.clearFormFeedback()
                    if (controller.previousBackStackEntry == null) controller.navigate(Routes.Welcome)
                    else controller.popBackStack()
                },
                onRegisterClick = { navigate(Routes.Register) },
                onLoginClick = auth::signIn,
                state = state,
            )
        }
    }
}

@Composable
private fun ProtectedNavHost(
    auth: AuthViewModel,
    factory: RecurraViewModelFactory,
    navigation: ProtectedNavigation,
    session: AuthSessionUi.Ready,
    reminder: ReminderDestination?,
    onReminderHandled: () -> Unit,
) {
    val controller = rememberNavController()
    val isCurrentSession = {
        (auth.uiState.value.session as? AuthSessionUi.Ready)?.sessionId == session.sessionId
    }
    val entry by controller.currentBackStackEntryAsState()
    NavigationBarAppearance(entry?.destination?.route != Routes.Add)
    val subscriptions = auth.sessionSubscriptions
    val screens = remember(factory, subscriptions, session.user.id) {
        factory.screens(subscriptions, session.user.id)
    }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val acknowledgeReminder by rememberUpdatedState(onReminderHandled)
    LaunchedEffect(reminder) {
        if (reminder != null) {
            val accessible = if (session.user.id != reminder.uid) false else try {
                withTimeoutOrNull(5_000) { factory.canOpenSubscription(reminder.subscriptionId) } == true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            if (isCurrentSession()) {
                controller.navigateTab(Routes.Home)
                if (accessible) {
                    editing = reminder.subscriptionId
                } else {
                    editing = null
                    navigation.clearEditor()
                }
                acknowledgeReminder()
            }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { factory.reminders?.ready(session.user.id) }
    val openEditor: (String) -> Unit = { editing = it }
    val openHome = { controller.navigateTab(Routes.Home) }
    val openPayments = { controller.navigateTab(Routes.Payments) }
    val openProfile = { controller.navigateTab(Routes.Profile) }
    val openAdd: () -> Unit = { controller.navigate(Routes.Add) { launchSingleTop = true } }

    NavHost(
        controller,
        startDestination = Routes.Home,
        enterTransition = { fadeIn(tween(NavigationFadeMillis)) },
        exitTransition = { fadeOut(tween(NavigationFadeMillis)) },
    ) {
        composable(Routes.Home) {
            val model: HomeViewModel = viewModel(factory = screens)
            val state by model.uiState.collectAsStateWithLifecycle()
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { model.refreshDate() }
            HomeScreen(
                userName = state.userName,
                subscriptions = state.subscriptions,
                sortOrder = state.sortOrder,
                onSortOrderChange = model::setSortOrder,
                statistics = state.statistics,
                nextPayment = state.nextPayment,
                activeCount = state.activeSubscriptionCount,
                onSubscriptionLongClick = openEditor,
                onSubscriptionClick = openEditor,
                onHomeClick = openHome,
                onPaymentsClick = openPayments,
                onProfileClick = openProfile,
                onAddClick = openAdd,
                loading = state.loading,
                error = state.error,
                onRetry = model::retry,
            )
        }
        composable(Routes.Payments) {
            val model: PaymentsViewModel = viewModel(factory = screens)
            val state by model.uiState.collectAsStateWithLifecycle()
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { model.refreshDate() }
            PaymentsScreen(
                userName = state.userName,
                payments = state.payments,
                monthlyTotal = state.monthlyTotal,
                onPaymentClick = openEditor,
                onHomeClick = openHome,
                onPaymentsClick = openPayments,
                onProfileClick = openProfile,
                onAddClick = openAdd,
                loading = state.loading,
                error = state.error,
                onRetry = model::retry,
            )
        }
        composable(Routes.Profile) {
            val model: ProfileViewModel = viewModel(factory = screens)
            val state by model.uiState.collectAsStateWithLifecycle()
            val authState by auth.uiState.collectAsStateWithLifecycle()
            val reminderModel: ReminderSettingsViewModel? =
                if (factory.reminders != null) viewModel(factory = screens) else null
            ProfileScreen(
                userName = state.userName,
                userEmail = state.email,
                subscriptionsCount = state.subscriptionCount,
                onLogout = auth::signOut,
                signingOut = authState.operation == AuthOperation.SIGN_OUT,
                onHomeClick = openHome,
                onPaymentsClick = openPayments,
                onProfileClick = openProfile,
                onAddClick = openAdd,
                loading = state.loading,
                error = state.error,
                onRetry = { model.retry(); auth.retry() },
                reminderSettings = reminderModel?.let { { ReminderSettingsSection(it) } },
            )
        }
        composable(Routes.Add) { route ->
            val model: CreateSubscriptionViewModel = viewModel(factory = screens)
            val state by model.uiState.collectAsStateWithLifecycle()
            val result = (state.submission as? SubscriptionSubmission.Confirmed)?.result
            LaunchedEffect(result?.sequence, route) {
                if (result != null) route.lifecycle.withResumed {
                    if (isCurrentSession() && controller.currentBackStackEntry == route && controller.popBackStack()) {
                        model.acknowledgeResult(result.sequence)
                    }
                }
            }
            CreateSubscriptionScreen(
                state,
                onCancel = { controller.popBackStack() },
                onSubmit = model::submit,
                onServiceChange = model::changeTitle,
                onAmountChange = model::changePrice,
                onDateChange = model::changeDate,
                onPeriodSelected = { model.changePeriod(it.toDomainPeriod()) },
            )
        }
    }
    editing?.let { id ->
        key(id) {
            val owner = remember(navigation, id) { navigation.editorFor(id) }
            val editor = remember(factory, subscriptions, id) { factory.editor(subscriptions, id) }
            val model: EditSubscriptionViewModel = viewModel(owner, factory = editor)
            val state by model.uiState.collectAsStateWithLifecycle(lifecycleOwner = LocalLifecycleOwner.current)
            EditSubscriptionBottomSheet(
                state,
                onDismiss = {
                    editing = null
                    navigation.clearEditor()
                },
                onResultHandled = model::acknowledgeResult,
                isCurrentSession = isCurrentSession,
                onServiceChange = model::changeTitle,
                onAmountChange = model::changePrice,
                onDateChange = model::changeDate,
                onPeriodSelected = { model.changePeriod(it.toDomainPeriod()) },
                onRetry = model::retryLoad,
                onSave = model::save,
                onPause = model::pause,
                onDelete = model::delete,
                onResume = model::resume,
            )
        }
    }
}

private fun NavHostController.navigateAuth(route: String, start: String) {
    if (currentDestination?.route == route) return
    navigate(route) {
        popUpTo(start) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun NavHostController.navigateTab(route: String) {
    if (currentDestination?.route == route) return
    navigate(route) {
        popUpTo(Routes.Home) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
