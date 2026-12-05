package com.parzij.recurra.ui.subscriptions

import android.content.res.Configuration
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.parzij.recurra.R
import com.parzij.recurra.domain.model.ValidationError
import com.parzij.recurra.ui.components.messageResource
import com.parzij.recurra.ui.theme.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class BillingPeriod(val months: Int, val label: String) {
    MONTH(1, "месяц"),
    THREE_MONTHS(3, "3 месяца"),
    SIX_MONTHS(6, "6 месяцев"),
    YEAR(12, "год");

    val homeLabel: String
        get() =
            when (this) {
                MONTH -> "в месяц"
                THREE_MONTHS -> "за 3 месяца"
                SIX_MONTHS -> "за 6 месяцев"
                YEAR -> "в год"
            }
}

data class AddSubscriptionForm(
    val service: String = "",
    val amount: String = "",
    val date: LocalDate? = null,
    val period: BillingPeriod = BillingPeriod.MONTH,
)

internal val FieldShape = RoundedCornerShape(16.dp)
private val DateFormat = DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.ROOT)
private val RussianCalendarLocale = Locale.forLanguageTag("ru-RU")

@OptIn(ExperimentalMaterial3Api::class)
private val RussianDatePickerSaver = listSaver<DatePickerState, Long>(
    save = { state ->
        listOf(
            state.selectedDateMillis ?: Long.MIN_VALUE,
            state.displayedMonthMillis,
            if (state.displayMode == DisplayMode.Input) 1L else 0L,
        )
    },
    restore = { saved ->
        DatePickerState(
            locale = RussianCalendarLocale,
            initialSelectedDateMillis = saved[0].takeUnless { it == Long.MIN_VALUE },
            initialDisplayedMonthMillis = saved[1],
            initialDisplayMode = if (saved[2] == 1L) DisplayMode.Input else DisplayMode.Picker,
        )
    },
)

internal val FieldTextStyle =
    TextStyle(
        fontFamily = OnestFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        color = Color.Black,
    )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SubscriptionFormFields(
    form: AddSubscriptionForm,
    onServiceChange: (String) -> Unit,
    onAmountChange: (String) -> Unit,
    onDateChange: (LocalDate) -> Unit,
    onPeriodSelected: (BillingPeriod) -> Unit,
    errors: Set<ValidationError> = emptySet(),
    readOnly: Boolean = false,
) {
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val serviceError = errors.message(ValidationError.TITLE_REQUIRED)
    val amountError = errors.message(ValidationError.INVALID_PRICE, ValidationError.PRICE_OUT_OF_RANGE)
    val dateError = errors.message(ValidationError.FIRST_PAYMENT_DATE_REQUIRED)
    Column {
        FormField("Сервис", serviceError) {
            SubscriptionTextField(
                form.service, onServiceChange, "Сервис", "Название сервиса", readOnly = readOnly,
            )
        }
        Spacer(Modifier.height(15.dp))
        FormField("Сумма списания", amountError) {
            SubscriptionTextField(
                form.amount,
                onAmountChange,
                "Сумма списания",
                stringResource(R.string.subscription_amount_placeholder),
                suffix = "₽",
                readOnly = readOnly,
                icon = R.drawable.ic_receipt_text,
                keyboardOptions =
                    KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                onKeyboardAction = { focus.clearFocus() },
            )
        }
        Spacer(Modifier.height(15.dp))
        FormField("Дата списания", dateError) {
            Row(
                Modifier.fillMaxWidth()
                    .heightIn(min = 60.dp)
                    .border(2.dp, RecurraSand, FieldShape)
                    .clip(FieldShape)
                    .clickable(role = Role.Button) {
                        focus.clearFocus()
                        showDatePicker = true
                    }
                    .semantics { contentDescription = "Дата списания" }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    form.date?.format(DateFormat) ?: "Выберите дату",
                    Modifier.weight(1f),
                    style = FieldTextStyle,
                    color = if (form.date == null) RecurraSlate else Color.Black,
                )
                Spacer(Modifier.width(12.dp))
                Icon(
                    painterResource(R.drawable.ic_calendar_outline_dark),
                    null,
                    Modifier.size(24.dp),
                    tint = Color.Unspecified,
                )
            }
        }
        Spacer(Modifier.height(15.dp))
        FormField("Периодичность", errors.message(ValidationError.BILLING_PERIOD_REQUIRED)) { BillingPeriodSelector(form.period, onPeriodSelected) }
    }
    if (showDatePicker) {
        val context = LocalContext.current
        val configuration = LocalConfiguration.current
        val russianConfiguration =
            remember(configuration) {
                Configuration(configuration).apply { setLocale(RussianCalendarLocale) }
            }
        val russianContext =
            remember(context, russianConfiguration) {
                context.createConfigurationContext(russianConfiguration)
            }
        CompositionLocalProvider(
            LocalContext provides russianContext,
            LocalConfiguration provides russianConfiguration,
            LocalResources provides russianContext.resources,
        ) {
            val picker = rememberSaveable(saver = RussianDatePickerSaver) {
                DatePickerState(
                    locale = RussianCalendarLocale,
                    initialSelectedDateMillis = form.date?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
                )
            }
            val colors = DatePickerDefaults.colors(
                containerColor = RecurraBackground,
                titleContentColor = RecurraSlate,
                headlineContentColor = RecurraNavy,
                weekdayContentColor = RecurraSlate,
                subheadContentColor = RecurraNavy,
                navigationContentColor = RecurraPlum,
                yearContentColor = RecurraNavy,
                currentYearContentColor = RecurraTeal,
                selectedYearContentColor = Color.White,
                selectedYearContainerColor = RecurraPlum,
                dayContentColor = RecurraNavy,
                selectedDayContentColor = Color.White,
                selectedDayContainerColor = RecurraPlum,
                todayContentColor = RecurraTeal,
                todayDateBorderColor = RecurraTeal,
                dividerColor = RecurraSand,
                dateTextFieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = RecurraPlum,
                    unfocusedBorderColor = RecurraSand,
                    cursorColor = RecurraPlum,
                ),
            )
            DatePickerDialog(
                colors = colors,
                onDismissRequest = { showDatePicker = false },
                confirmButton = {
                    TextButton(
                        enabled = picker.selectedDateMillis != null,
                        onClick = {
                            picker.selectedDateMillis?.let {
                                onDateChange(
                                    Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                                )
                            }
                            showDatePicker = false
                        },
                    ) {
                        Text("Выбрать")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDatePicker = false }) { Text("Отмена") }
                },
            ) {
                CompositionLocalProvider(
                    LocalContext provides russianContext,
                    LocalConfiguration provides russianConfiguration,
                    LocalResources provides russianContext.resources,
                ) {
                    DatePicker(
                        state = picker,
                        colors = colors,
                        dateFormatter =
                            remember {
                                DatePickerDefaults.dateFormatter(selectedDateSkeleton = "ddMMyyyy")
                            },
                    )
                }
            }
        }
    }
}

@Composable
internal fun SubscriptionPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().heightIn(min = 60.dp),
        shape = FieldShape,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        colors = recurraPrimaryButtonColors(),
    ) {
        Text(
            text,
            style =
                FieldTextStyle.copy(
                    color = LocalContentColor.current,
                    fontSize = 20.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun FormField(label: String, error: String? = null, content: @Composable () -> Unit) {
    Text(
        label,
        style = FieldTextStyle.copy(fontSize = 16.sp, lineHeight = 21.sp),
        color = RecurraSlate,
    )
    Spacer(Modifier.height(8.dp))
    content()
    if (error != null)
        Text(
            error,
            Modifier.padding(top = 4.dp),
            style = FieldTextStyle.copy(fontSize = 13.sp, lineHeight = 18.sp, color = RecurraRed),
        )
}

@Composable
private fun SubscriptionTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    @DrawableRes icon: Int? = null,
    suffix: String? = null,
    readOnly: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
    onKeyboardAction: KeyboardActionHandler? = null,
) {
    val field = rememberTextFieldState(initialText = value)
    val currentValue by rememberUpdatedState(value)
    val onChange by rememberUpdatedState(onValueChange)
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.collect { text ->
            if (text != currentValue) onChange(text)
        }
    }

    BasicTextField(
        state = field,
        readOnly = readOnly,
        lineLimits = if (suffix == null) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(),
        outputTransformation = remember(suffix) {
            suffix?.let { OutputTransformation { if (length > 0) append("\u00A0$it") } }
        },
        textStyle = FieldTextStyle,
        cursorBrush = SolidColor(RecurraPlum),
        keyboardOptions = keyboardOptions,
        onKeyboardAction = onKeyboardAction,
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(min = 60.dp)
                .border(2.dp, RecurraSand, FieldShape)
                .semantics { contentDescription = label },
        decorator = { inner ->
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    if (field.text.isEmpty() && placeholder.isNotEmpty())
                        Text(placeholder, style = FieldTextStyle, color = RecurraSlate)
                    inner()
                }
                if (icon != null) {
                    Spacer(Modifier.width(12.dp))
                    Icon(
                        painterResource(icon),
                        null,
                        Modifier.size(24.dp),
                        tint = Color.Unspecified,
                    )
                }
            }
        },
    )
}

@Composable
fun BillingPeriodSelector(
    selectedPeriod: BillingPeriod,
    onPeriodSelected: (BillingPeriod) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .border(2.dp, RecurraSand, FieldShape)
            .clip(FieldShape)
            .selectableGroup()
            .padding(5.dp),
    ) {
        val fontScale = LocalDensity.current.fontScale
        val columns = if (maxWidth >= 310.dp * fontScale) 4 else 2
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            BillingPeriod.entries.chunked(columns).forEach { periods ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    periods.forEach { period ->
                        val selected = period == selectedPeriod
                        Box(
                            Modifier.weight(1f)
                                .heightIn(min = 50.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) RecurraPlum else Color.Transparent)
                                .selectable(
                                    selected = selected,
                                    role = Role.Tab,
                                    onClick = { onPeriodSelected(period) },
                                )
                                .padding(horizontal = 2.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                period.label,
                                style = FieldTextStyle.copy(fontSize = 16.sp, lineHeight = 21.sp),
                                color = if (selected) Color.White else RecurraSlate,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Set<ValidationError>.message(vararg candidates: ValidationError): String? =
    candidates.firstOrNull { it in this }?.let { stringResource(it.messageResource()) }
