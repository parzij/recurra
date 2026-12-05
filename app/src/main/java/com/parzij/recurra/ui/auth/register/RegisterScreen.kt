package com.parzij.recurra.ui.auth.register

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import com.parzij.recurra.domain.model.ValidationError
import com.parzij.recurra.ui.components.ScreenFeedback
import com.parzij.recurra.ui.theme.RecurraRed
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.parzij.recurra.R
import com.parzij.recurra.ui.auth.*
import com.parzij.recurra.ui.theme.RecurraTheme

@Composable
fun RegisterScreen(
    modifier: Modifier = Modifier,
    onBackClick: () -> Unit = {},
    onLoginClick: () -> Unit = {},
    onRegisterClick:
        (
            name: String,
            email: String,
            password: String,
            confirmation: String,
            termsAccepted: Boolean,
        ) -> Unit =
        { _, _, _, _, _ ->
        },
    state: AuthUiState = AuthUiState(),
) {
    val name = rememberTextFieldState()
    val email = rememberTextFieldState()
    val password = remember { TextFieldState() }
    val confirmation = remember { TextFieldState() }
    var termsAccepted by rememberSaveable { mutableStateOf(false) }
    val submitting = state.operation != null
    var showSubmittedEmailError by rememberSaveable(email.text.toString()) { mutableStateOf(false) }
    var showSubmittedPasswordError by remember(password.text) { mutableStateOf(false) }
    var showSubmittedConfirmationError by remember(password.text, confirmation.text) { mutableStateOf(false) }
    val canSubmit = !submitting && name.text.isNotBlank() && email.text.isNotBlank() &&
        password.text.isNotEmpty() && confirmation.text.isNotEmpty() && termsAccepted
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val next = KeyboardActionHandler { focus.moveFocus(androidx.compose.ui.focus.FocusDirection.Down) }
    val done = KeyboardActionHandler {
        focus.clearFocus()
        keyboard?.hide()
    }

    AuthLayout(
        title = R.string.auth_register_title,
        subtitle = R.string.auth_register_subtitle,
        footerPrompt = R.string.auth_register_footer,
        footerAction = R.string.welcome_login,
        onBackClick = onBackClick,
        onFooterClick = onLoginClick,
        logoToContentSpacing = 45.dp,
        modifier = modifier,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
            AuthTextField(
                name,
                R.string.auth_name,
                R.drawable.ic_user_outline_dark,
                error = state.validationMessage(ValidationError.NAME_REQUIRED),
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next,
                    ),
                onKeyboardAction = next,
            )
            AuthTextField(
                email,
                R.string.auth_email,
                R.drawable.ic_sms,
                singleLine = false,
                error = if (showSubmittedEmailError) state.validationMessage(ValidationError.INVALID_EMAIL) else null,
                keyboardOptions =
                    KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                onKeyboardAction = next,
            )
            AuthPasswordField(
                password,
                R.string.auth_password,
                error = if (showSubmittedPasswordError) {
                    state.validationMessage(ValidationError.PASSWORD_TOO_SHORT)
                } else null,
                imeAction = ImeAction.Next,
                onKeyboardAction = next,
            )
            AuthPasswordField(
                confirmation,
                R.string.auth_password_confirmation,
                error = if (showSubmittedConfirmationError) {
                    state.validationMessage(ValidationError.PASSWORDS_DO_NOT_MATCH)
                } else null,
                onKeyboardAction = done,
            )
        }
        Spacer(Modifier.height(20.dp))
        AuthConsent(termsAccepted, { termsAccepted = it })
        state.validationMessage(ValidationError.TERMS_NOT_ACCEPTED)?.let {
            Text(it, color = RecurraRed)
        }
        Spacer(Modifier.height(20.dp))
        AuthButton(
            R.string.auth_register_title,
            enabled = canSubmit,
            onClick = {
                focus.clearFocus()
                keyboard?.hide()
                showSubmittedEmailError = true
                showSubmittedPasswordError = true
                showSubmittedConfirmationError = true
                onRegisterClick(
                    name.text.toString(), email.text.toString(), password.text.toString(),
                    confirmation.text.toString(), termsAccepted,
                )
            },
        )
        ScreenFeedback(submitting, state.error)
    }
}

@Preview(showSystemUi = true)
@Composable
fun RegisterScreenPreview() {
    RecurraTheme { RegisterScreen() }
}
