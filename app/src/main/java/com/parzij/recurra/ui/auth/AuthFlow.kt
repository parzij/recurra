package com.parzij.recurra.ui.auth

import com.parzij.recurra.ui.components.screenContentWidth
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parzij.recurra.R
import com.parzij.recurra.di.RecurraViewModelFactory
import com.parzij.recurra.notification.ReminderDestination
import com.parzij.recurra.domain.model.ValidationError
import com.parzij.recurra.ui.components.ScreenFeedback
import com.parzij.recurra.ui.components.messageResource
import com.parzij.recurra.ui.navigation.RecurraNavHost
import com.parzij.recurra.ui.theme.NavigationBarAppearance
import com.parzij.recurra.ui.theme.RecurraBackground
import com.parzij.recurra.ui.components.Logo

@Composable
fun AuthFlow(
    auth: AuthViewModel,
    factory: RecurraViewModelFactory,
    reminder: ReminderDestination?,
    onReminderHandled: () -> Unit,
) {
    val state = auth.uiState.collectAsStateWithLifecycle()
    val session by remember(state) { derivedStateOf(structuralEqualityPolicy()) { state.value.session } }
    RecurraNavHost(auth, session, factory, reminder, onReminderHandled)
}

@Composable
internal fun AuthUiState.validationMessage(error: ValidationError): String? =
    if (error in validationErrors) stringResource(error.messageResource()) else null

@Composable
internal fun SessionStatusScreen(auth: AuthViewModel) {
    val state by auth.uiState.collectAsStateWithLifecycle()
    val profile = state.session as? AuthSessionUi.NeedsProfile
    val loadingProfile = state.session as? AuthSessionUi.LoadingProfile
    val name = rememberSaveable(profile?.userId ?: loadingProfile?.userId, saver = TextFieldState.Saver) {
        TextFieldState()
    }

    val starting = state.session is AuthSessionUi.Checking || loadingProfile != null
    if (starting) {
        StartupScreen(
            phase = state.session,
            error = state.error,
            canRetry = state.operation == null,
            onRetry = auth::retryStartup,
            onSignOut = auth::signOut,
        )
        return
    }

    NavigationBarAppearance(false)
    val verification = state.session as? AuthSessionUi.VerifyEmail
    val isLoading = state.operation == AuthOperation.VERIFY_EMAIL
    val focus = LocalFocusManager.current

    Column(
        Modifier.fillMaxSize().background(RecurraBackground).safeDrawingPadding()
            .imePadding().screenContentWidth().verticalScroll(rememberScrollState()).padding(30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Logo()
        if (verification != null) {
            Text(stringResource(R.string.verify_email_title))
            Text(stringResource(R.string.verify_email_message, verification.email))
            if (state.verificationEmailSent) Text(stringResource(R.string.verify_email_sent))
            if (state.verificationStillPending) Text(stringResource(R.string.verify_email_pending))
            AuthButton(
                R.string.verify_email_check,
                onClick = auth::checkEmailVerification,
                enabled = state.operation == null,
            )
            TextButton(onClick = auth::sendVerificationEmail, enabled = state.operation == null) {
                Text(stringResource(R.string.verify_email_resend))
            }
        }
        if (profile != null) {
            Text(stringResource(R.string.restore_profile))
            Text(stringResource(R.string.restore_profile_subtitle))
            if (profile.nameRequired) {
                AuthTextField(
                    name, R.string.auth_name, R.drawable.ic_user_outline_dark,
                    error = state.validationMessage(ValidationError.NAME_REQUIRED),
                )
                AuthButton(R.string.restore_profile_action, enabled = name.text.isNotBlank() && state.operation == null, onClick = {
                    focus.clearFocus()
                    auth.restoreProfile(name.text.toString())
                })
            }
        }
        ScreenFeedback(isLoading, state.error, onRetry = auth::retry)
        if (profile != null && !profile.nameRequired && state.error == null) {
            AuthButton(R.string.restore_profile_action, onClick = auth::retry)
        }
        if (profile != null || verification != null) {
            TextButton(onClick = auth::signOut, enabled = state.operation == null) {
                Text(stringResource(R.string.profile_logout))
            }
        }
    }
}
