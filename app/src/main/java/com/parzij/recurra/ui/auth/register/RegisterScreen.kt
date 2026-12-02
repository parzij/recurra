package com.parzij.recurra.ui.auth.register

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import com.parzij.recurra.domain.model.ValidationError
import com.parzij.recurra.domain.model.ValidationResult
import com.parzij.recurra.domain.usecase.auth.AuthValidation
import com.parzij.recurra.ui.components.ScreenFeedback
import com.parzij.recurra.ui.theme.RecurraRed
import androidx.compose.ui.res.stringResource
import com.parzij.recurra.ui.components.messageResource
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
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var termsAccepted by rememberSaveable { mutableStateOf(false) }
    val submitting = state.operation != null
    val validation = AuthValidation.registration(name, email, password, confirmation, termsAccepted)
    val canSubmit = !submitting && validation is ValidationResult.Valid
    val errors = (validation as? ValidationResult.Invalid)?.errors.orEmpty()
    val invalidEmail = email.isNotBlank() && ValidationError.INVALID_EMAIL in errors
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val next =
        KeyboardActions(onNext = { focus.moveFocus(androidx.compose.ui.focus.FocusDirection.Down) })
    val done =
        KeyboardActions(
            onDone = {
                focus.clearFocus()
                keyboard?.hide()
            }
        )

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
                { name = it },
                R.string.auth_name,
                R.drawable.ic_user_outline_dark,
                error = state.validationMessage(ValidationError.NAME_REQUIRED),
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next,
                    ),
                keyboardActions = next,
            )
            AuthTextField(
                email,
                { email = it },
                R.string.auth_email,
                R.drawable.ic_sms,
                singleLine = false,
                error = if (invalidEmail) stringResource(ValidationError.INVALID_EMAIL.messageResource())
                    else state.validationMessage(ValidationError.INVALID_EMAIL),
                keyboardOptions =
                    KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                keyboardActions = next,
            )
            AuthPasswordField(
                password,
                { password = it },
                R.string.auth_password,
                error = if (password.isNotEmpty() && ValidationError.PASSWORD_TOO_SHORT in
                    errors
                ) stringResource(ValidationError.PASSWORD_TOO_SHORT.messageResource())
                else state.validationMessage(ValidationError.PASSWORD_TOO_SHORT),
                imeAction = ImeAction.Next,
                keyboardActions = next,
            )
            AuthPasswordField(
                confirmation,
                { confirmation = it },
                R.string.auth_password_confirmation,
                error = if (confirmation.isNotEmpty() && ValidationError.PASSWORDS_DO_NOT_MATCH in
                    errors
                ) stringResource(ValidationError.PASSWORDS_DO_NOT_MATCH.messageResource())
                else state.validationMessage(ValidationError.PASSWORDS_DO_NOT_MATCH),
                keyboardActions = done,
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
                onRegisterClick(name, email, password, confirmation, termsAccepted)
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
