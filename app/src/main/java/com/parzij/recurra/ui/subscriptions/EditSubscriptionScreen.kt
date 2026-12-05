package com.parzij.recurra.ui.subscriptions

import androidx.compose.ui.res.dimensionResource
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.parzij.recurra.R
import com.parzij.recurra.domain.model.SubscriptionStatus
import com.parzij.recurra.ui.components.ScreenFeedback
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import com.parzij.recurra.ui.theme.*
import java.time.LocalDate
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditSubscriptionBottomSheet(
    state: EditSubscriptionUiState,
    onDismiss: () -> Unit,
    onResultHandled: (Long) -> Unit,
    onServiceChange: (String) -> Unit,
    onAmountChange: (String) -> Unit,
    onDateChange: (LocalDate) -> Unit,
    onPeriodSelected: (BillingPeriod) -> Unit,
    onRetry: () -> Unit,
    onSave: () -> Unit,
    onPause: () -> Unit,
    onDelete: () -> Unit,
    onResume: () -> Unit,
    isCurrentSession: () -> Boolean,
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val saving = state.submission == SubscriptionSubmission.Saving
    val result = (state.submission as? SubscriptionSubmission.Confirmed)?.result
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    val close = {
        focus.clearFocus()
        if (saving) {
            confirmLeave = true
            if (!sheetState.isVisible) scope.launch { sheetState.show() }
        } else if (result == null) scope.launch {
            try {
                sheetState.hide()
            } finally {
                if (scope.isActive) onDismiss()
            }
        }
        Unit
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(result?.sequence, lifecycle) {
        if (result != null) {
            if (lifecycle.withResumed { isCurrentSession() }) {
                sheetState.hide()
                lifecycle.withResumed {
                    if (isCurrentSession()) {
                        onDismiss()
                        onResultHandled(result.sequence)
                    }
                }
            }
        }
    }
    if (confirmLeave) PendingWriteDialog(onDismiss = { confirmLeave = false }, onLeave = onDismiss)

    ModalBottomSheet(
        onDismissRequest = close,
        sheetGesturesEnabled = !saving && result == null,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = RecurraBackground,
        dragHandle = null,
    ) {
        Column(
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = dimensionResource(R.dimen.screen_margin))
                .padding(top = 25.dp, bottom = 25.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Редактировать подписку",
                    Modifier.weight(1f),
                    style =
                        FieldTextStyle.copy(
                            fontSize = 24.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                )
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = close, modifier = Modifier.size(48.dp)) {
                    Icon(
                        painterResource(R.drawable.ic_arrow_down),
                        "Закрыть редактирование",
                        Modifier.size(24.dp),
                        tint = Color.Black,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            val draft = state.draft
            val error = (state.submission as? SubscriptionSubmission.Failed)?.error ?: state.loadError
            if (state.missing) {
                Text(stringResource(R.string.error_subscription_missing), color = RecurraRed)
            } else {
                if (draft != null) {
                    val enabled = state.submission.canSubmit() && !state.loading
                    val validationErrors = draft.validationErrors()
                    SubscriptionFormFields(
                        draft.toForm(), onServiceChange, onAmountChange, onDateChange,
                        onPeriodSelected,
                        errors = state.fieldErrors + draft.visibleErrors(validationErrors),
                        readOnly = !enabled,
                    )
                    Spacer(Modifier.height(24.dp))
                    SubscriptionPrimaryButton(
                        "Сохранить изменения",
                        enabled = enabled && validationErrors.isEmpty(),
                        onClick = {
                            focus.clearFocus()
                            onSave()
                        },
                    )
                    Spacer(Modifier.height(15.dp))
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val fontScale = LocalDensity.current.fontScale
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            maxItemsInEachRow = if (maxWidth >= 300.dp * fontScale) 2 else 1,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val paused = state.status == SubscriptionStatus.PAUSED
                            SubscriptionManagementButton(
                                text = if (paused) "Возобновить" else "Приостановить",
                                icon = if (paused) R.drawable.ic_play_circle else R.drawable.ic_pause_circle,
                                color = if (paused) RecurraTeal else RecurraSlate,
                                modifier = Modifier.weight(1f),
                                enabled = enabled,
                                onClick = if (paused) onResume else onPause,
                            )
                            SubscriptionManagementButton(
                                "Удалить", R.drawable.ic_trash, RecurraRed, Modifier.weight(1f),
                                onClick = onDelete, enabled = enabled,
                            )
                        }
                    }
                }
                ScreenFeedback(
                    state.loading || saving, error,
                    onRetry = if (state.loadError != null) onRetry else null,
                    waiting = saving,
                )
            }
        }
    }
}

@Composable
private fun SubscriptionManagementButton(
    text: String,
    @DrawableRes icon: Int,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    enabled: Boolean,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 60.dp),
        shape = FieldShape,
        border = BorderStroke(2.dp, color),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
    ) {
        Icon(
            painterResource(icon),
            null,
            Modifier.size(if (icon == R.drawable.ic_play_circle) 24.dp else 22.dp),
            tint = color,
        )
        Spacer(Modifier.width(6.dp))
        Text(text, style = FieldTextStyle.copy(fontSize = 15.sp, lineHeight = 20.sp, color = color))
    }
}

@Preview(showBackground = true)
@Composable
fun EditSubscriptionBottomSheetPreview() {
    RecurraTheme {
        EditSubscriptionBottomSheet(
            EditSubscriptionUiState(
                "youtube", SubscriptionDraft("YouTube Premium", "299", LocalDate.of(2026, 11, 4)),
                SubscriptionStatus.ACTIVE, loading = false,
            ),
            {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, { true },
        )
    }
}
