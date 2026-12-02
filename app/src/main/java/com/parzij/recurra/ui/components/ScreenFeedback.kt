package com.parzij.recurra.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.parzij.recurra.R
import com.parzij.recurra.domain.model.RepositoryError
import com.parzij.recurra.domain.model.ValidationError
import com.parzij.recurra.ui.session.UiError
import com.parzij.recurra.ui.theme.RecurraPlum
import com.parzij.recurra.ui.theme.RecurraRed

@Composable
internal fun ScreenFeedback(
    loading: Boolean,
    error: UiError?,
    onRetry: (() -> Unit)? = null,
    waiting: Boolean = false,
) {
    if (!loading && error == null) return
    Column(
        Modifier.fillMaxWidth().padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(color = RecurraPlum)
            Text(stringResource(if (waiting) R.string.waiting_for_save else R.string.loading))
        }
        if (error != null) {
            Text(stringResource(error.messageResource()), color = RecurraRed)
            if (onRetry != null) TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
        }
    }
}

internal fun UiError.messageResource(): Int = when (this) {
    UiError.FinancialOverflow -> R.string.error_overflow
    UiError.Unexpected -> R.string.error_generic
    is UiError.Repository -> when (reason) {
        RepositoryError.NETWORK_UNAVAILABLE -> R.string.error_network
        RepositoryError.PERMISSION_DENIED -> R.string.error_access
        RepositoryError.INVALID_CREDENTIALS -> R.string.error_credentials
        RepositoryError.ACCOUNT_ALREADY_EXISTS -> R.string.error_account_exists
        RepositoryError.NOT_FOUND -> R.string.error_subscription_missing
        RepositoryError.INVALID_DOCUMENT -> R.string.error_document
        RepositoryError.PROFILE_IDENTITY_INCOMPLETE -> R.string.error_profile_identity
        RepositoryError.UNAUTHENTICATED, RepositoryError.SESSION_CHANGED -> R.string.error_session
        RepositoryError.SERVICE_FAILURE -> R.string.error_generic
    }
}

internal fun ValidationError.messageResource(): Int = when (this) {
    ValidationError.NAME_REQUIRED -> R.string.error_name
    ValidationError.INVALID_EMAIL -> R.string.error_email
    ValidationError.PASSWORD_REQUIRED -> R.string.error_password
    ValidationError.PASSWORD_TOO_SHORT -> R.string.error_password_length
    ValidationError.PASSWORDS_DO_NOT_MATCH -> R.string.error_password_match
    ValidationError.TERMS_NOT_ACCEPTED -> R.string.error_terms
    ValidationError.TITLE_REQUIRED -> R.string.error_subscription_title
    ValidationError.INVALID_PRICE -> R.string.error_subscription_price
    ValidationError.PRICE_OUT_OF_RANGE -> R.string.error_subscription_price_range
    ValidationError.FIRST_PAYMENT_DATE_REQUIRED -> R.string.error_subscription_date
    ValidationError.BILLING_PERIOD_REQUIRED -> R.string.error_subscription_period
}
