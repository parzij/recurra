package com.parzij.recurra.ui.auth.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import com.parzij.recurra.domain.model.ValidationError
import com.parzij.recurra.ui.components.ScreenFeedback
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.parzij.recurra.R
import com.parzij.recurra.ui.auth.*
import com.parzij.recurra.ui.theme.RecurraTheme

@Composable
fun LoginScreen(
    modifier: Modifier = Modifier,
    onBackClick: () -> Unit = {},
    onRegisterClick: () -> Unit = {},
    onLoginClick: (email: String, password: String) -> Unit = { _, _ -> },
    state: AuthUiState = AuthUiState(),
) {
    val email = rememberTextFieldState()
    val password = remember { TextFieldState() }
    val submitting = state.operation != null
    var showSubmittedEmailError by rememberSaveable(email.text.toString()) { mutableStateOf(false) }
    var showSubmittedPasswordError by remember(password.text) { mutableStateOf(false) }
    val canSubmit = !submitting && email.text.isNotBlank() && password.text.isNotEmpty()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val submit = {
        if (canSubmit) {
            focus.clearFocus()
            keyboard?.hide()
            showSubmittedEmailError = true
            showSubmittedPasswordError = true
            onLoginClick(email.text.toString(), password.text.toString())
        }
    }
    AuthLayout(
        title = R.string.auth_login_title,
        subtitle = R.string.auth_login_subtitle,
        footerPrompt = R.string.auth_login_footer,
        footerAction = R.string.auth_register_title,
        onBackClick = onBackClick,
        onFooterClick = onRegisterClick,
        logoToContentSpacing = 152.dp,
        modifier = modifier,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
            AuthTextField(
                email,
                R.string.auth_email,
                R.drawable.ic_sms,
                singleLine = false,
                error = if (showSubmittedEmailError) state.validationMessage(ValidationError.INVALID_EMAIL) else null,
                keyboardOptions =
                    KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                onKeyboardAction = { focus.moveFocus(androidx.compose.ui.focus.FocusDirection.Down) },
            )
            AuthPasswordField(
                password,
                R.string.auth_password,
                onKeyboardAction = { submit() },
                error = if (showSubmittedPasswordError) {
                    state.validationMessage(ValidationError.PASSWORD_TOO_SHORT)
                        ?: state.validationMessage(ValidationError.PASSWORD_REQUIRED)
                } else null,
            )
        }
        Spacer(Modifier.height(20.dp))
        AuthButton(R.string.welcome_login, submit, enabled = canSubmit)
        ScreenFeedback(submitting, state.error)
    }
}

@Preview(showSystemUi = true)
@Composable
fun LoginScreenPreview() {
    RecurraTheme { LoginScreen() }
}
