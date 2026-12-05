package com.parzij.recurra.ui.subscriptions

import com.parzij.recurra.ui.components.Logo
import com.parzij.recurra.ui.components.screenContentWidth
import androidx.compose.ui.res.dimensionResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.parzij.recurra.R
import com.parzij.recurra.ui.components.ScreenFeedback
import com.parzij.recurra.ui.theme.*
import java.time.LocalDate

@Composable
internal fun CreateSubscriptionScreen(
    state: CreateSubscriptionUiState,
    onCancel: () -> Unit,
    onSubmit: () -> Unit,
    onServiceChange: (String) -> Unit,
    onAmountChange: (String) -> Unit,
    onDateChange: (LocalDate) -> Unit,
    onPeriodSelected: (BillingPeriod) -> Unit,
    modifier: Modifier = Modifier,
) {
    val saving = state.submission == SubscriptionSubmission.Saving
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    val cancel = { if (saving) confirmLeave = true else onCancel() }
    BackHandler(enabled = saving, onBack = cancel)
    if (confirmLeave) {
        PendingWriteDialog(onDismiss = { confirmLeave = false }, onLeave = onCancel)
    }
    val focus = LocalFocusManager.current
    val draft = state.draft
    val validationErrors = draft.validationErrors()

    Column(
        modifier
            .fillMaxSize()
            .background(RecurraBackground)
            .safeDrawingPadding()
            .imePadding()
            .screenContentWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = dimensionResource(R.dimen.screen_margin), vertical = 30.dp)
    ) {
        Logo()
        Spacer(Modifier.height(25.dp))
        Text(
            "Новая подписка",
            style =
                FieldTextStyle.copy(
                    fontSize = 24.sp,
                    lineHeight = 30.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
        )
        Spacer(Modifier.height(5.dp))
        Text(
            "Добавьте подписку, чтобы учитывать расходы",
            style =
                FieldTextStyle.copy(
                    fontSize = 16.sp,
                    lineHeight = 21.sp,
                    color = RecurraSlate,
                ),
        )
        Spacer(Modifier.height(24.dp))
        SubscriptionFormFields(
            draft.toForm(),
            onServiceChange,
            onAmountChange,
            onDateChange,
            onPeriodSelected,
            errors = state.fieldErrors + draft.visibleErrors(validationErrors),
            readOnly = !state.submission.canSubmit(),
        )
        Spacer(Modifier.height(24.dp))
        SubscriptionPrimaryButton(
            text = "Добавить подписку",
            enabled = state.submission.canSubmit() && validationErrors.isEmpty(),
            onClick = {
                focus.clearFocus()
                onSubmit()
            },
        )
        ScreenFeedback(saving, (state.submission as? SubscriptionSubmission.Failed)?.error, waiting = true)
        Spacer(Modifier.height(15.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                "Отмена",
                Modifier.clip(FieldShape)
                    .clickable(role = Role.Button, onClick = cancel)
                    .heightIn(min = 48.dp)
                    .wrapContentHeight()
                    .padding(horizontal = 20.dp),
                style = FieldTextStyle.copy(color = RecurraRed),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun AddSubscriptionScreenPreview() {
    RecurraTheme {
        CreateSubscriptionScreen(
            CreateSubscriptionUiState(SubscriptionDraft("YouTube Premium", "299", LocalDate.of(2026, 11, 4))),
            {}, {}, {}, {}, {}, {},
        )
    }
}

@Preview(showBackground = true)
@Composable
fun BillingPeriodSelectorPreview() {
    RecurraTheme { BillingPeriodSelector(BillingPeriod.THREE_MONTHS, {}) }
}
