package com.parzij.recurra.ui.subscriptions

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.saveable.rememberSaveable
import com.parzij.recurra.domain.model.ValidationResult
import com.parzij.recurra.domain.usecase.subscription.SubscriptionValidation
import com.parzij.recurra.ui.session.toDomainPeriod
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.parzij.recurra.testing.captureDeviceScreenshot
import com.parzij.recurra.ui.theme.RecurraTheme
import java.io.File
import java.time.LocalDate
import java.util.TimeZone
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class CreateSubscriptionScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun rubleSuffixFollowsAmountWhileTypingAndClearing() {
        compose.setContent { RecurraTheme { TestCreateForm(onCancel = {}) } }
        val amount = compose.onNodeWithContentDescription("Сумма списания")
        val placeholder = compose.onNodeWithText("Введите сумму", useUnmergedTree = true)
        placeholder.assertExists()
        amount.performScrollTo().performClick().performTextInput("1")
        amount.assertTextContains("1\u00A0₽")
        placeholder.assertDoesNotExist()
        amount.performTextInput("2")
        amount.assertTextContains("12\u00A0₽")
        amount.performTextInputSelection(TextRange(1))
        amount.performTextInput("9")
        amount.assertTextContains("192\u00A0₽")
        amount.assert(SemanticsMatcher.expectValue(SemanticsProperties.InputText, AnnotatedString("192")))
        amount.performTextClearance()
        amount.performKeyInput { pressKey(Key.Backspace) }
        amount.assertTextContains("")
        placeholder.assertExists()
    }

    @Test
    fun fullAmountRemainsVisibleOnCompactScreenWithLargeText() {
        val value = Long.MAX_VALUE.toString()
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
                RecurraTheme {
                    var price by remember { mutableStateOf("") }
                    CreateSubscriptionScreen(
                        state = CreateSubscriptionUiState(SubscriptionDraft(price = price)),
                        onCancel = {},
                        onSubmit = {},
                        onServiceChange = {},
                        onAmountChange = { price = it },
                        onDateChange = {},
                        onPeriodSelected = {},
                        modifier = Modifier.width(320.dp),
                    )
                }
            }
        }
        val amount = compose.onNodeWithContentDescription("Сумма списания")
        amount.performScrollTo().performTextInput(value)
        amount.assertTextContains("$value\u00A0₽")
        val layouts = mutableListOf<TextLayoutResult>()
        amount.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
        val layout = layouts.single()
        assertTrue(layout.lineCount > 1)
        assertFalse(layout.hasVisualOverflow)
        val lastIndex = layout.layoutInput.text.lastIndex
        assertEquals(lastIndex + 1, layout.getLineEnd(layout.lineCount - 1))
        assertTrue(layout.getBoundingBox(0).left >= 0f)
        assertTrue(layout.getBoundingBox(lastIndex).right <= layout.size.width)
        assertTrue(layout.getLineStart(layout.lineCount - 1) < value.length)
    }

    @Test
    fun russianCalendarStartsOnMonday() {
        val form = mutableStateOf(AddSubscriptionForm(date = LocalDate.of(2026, 11, 4)))
        compose.setContent {
            RecurraTheme {
                TestCreateContent(
                    form.value,
                    {},
                    {},
                    { form.value = form.value.copy(date = it) },
                    {},
                    {},
                    {},
                )
            }
        }
        compose.onNodeWithContentDescription("Дата списания").performScrollTo().performClick()
        compose.waitForIdle()
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        android.os.SystemClock.sleep(250)
        captureDeviceScreenshot().let { bitmap ->
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            File(context.cacheDir, "add-calendar-ru.png").outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
        val headers =
            listOf(
                    "понедельник",
                    "вторник",
                    "среда",
                    "четверг",
                    "пятница",
                    "суббота",
                    "воскресенье",
                )
                .map {
                    compose
                        .onNodeWithContentDescription(it, useUnmergedTree = true)
                        .fetchSemanticsNode()
                        .boundsInRoot
                }
        headers.zipWithNext().forEach { (a, b) ->
            assertTrue(a.left < b.left)
            assertEquals(a.top, b.top, 1f)
        }
        compose.onNodeWithText("Выберите дату").assertExists()
        val firstDay =
            compose
                .onNode(hasText("Воскресенье, 1 ноября", substring = true) and hasClickAction())
                .fetchSemanticsNode()
                .boundsInRoot
        assertEquals(headers.last().center.x, firstDay.center.x, 1f)
        compose.onNodeWithContentDescription("Перейти к следующему месяцу").performClick()
        compose.onNodeWithContentDescription("Перейти к предыдущему месяцу").performClick()
        compose
            .onNodeWithContentDescription("Включите, чтобы изменить год", substring = true)
            .performClick()
        compose.onNode(hasText("2027", substring = true) and hasClickAction()).performClick()
        compose.onNode(hasText("15", substring = true) and hasClickAction()).performClick()
        compose.onNodeWithText("Выбрать").performClick()
        compose.onNodeWithText("15.11.2027").assertExists()
    }

    @Test
    fun validationInputPeriodsDateAndSubmit() {
        var result: AddSubscriptionForm? = null
        var cancelled = false
        val previousZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
        try {
            compose.setContent {
                RecurraTheme {
                    TestCreateForm(
                        onCancel = { cancelled = true },
                        onAddSubscription = { result = it },
                    )
                }
            }
            val submit = compose.onNodeWithText("Добавить подписку")
            submit.performScrollTo().assertIsNotEnabled().captureToImage().asAndroidBitmap().let {
                assertEquals(0xFFD8D8DB.toInt(), it.getPixel(it.width / 12, it.height / 2))
            }
            assertNull(result)
            compose
                .onNodeWithContentDescription("Сервис")
                .performScrollTo()
                .performTextInput("YouTube Премиум")
            compose
                .onNodeWithContentDescription("Сумма списания")
                .performScrollTo()
                .performTextInput("99,50")
            compose.onNodeWithContentDescription("Сумма списания").performImeAction()
            compose.waitUntil(timeoutMillis = 5_000) {
                ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
                    ?.isVisible(WindowInsetsCompat.Type.ime()) != true
            }
            compose
                .onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))
                .assertHeightIsAtLeast(60.dp)
            for (period in BillingPeriod.entries) {
                compose
                    .onNodeWithText(period.label)
                    .performScrollTo()
                    .performClick()
                    .assertIsSelected()
                    .assertHeightIsAtLeast(50.dp)
                BillingPeriod.entries
                    .filter { it != period }
                    .forEach {
                        compose.onNodeWithText(it.label).assertIsNotSelected()
                    }
            }
            compose.onNodeWithContentDescription("Дата списания").performScrollTo().performClick()
            compose.onNodeWithText("Выбрать").assertIsNotEnabled()

            compose.onNode(hasText("15", substring = true) and hasClickAction()).performClick()
            compose.onNodeWithText("Выбрать").assertIsEnabled().performClick()
            compose.onNodeWithText("Добавить подписку").performScrollTo().assertIsNotEnabled()
            compose.onNodeWithText("Введите целую сумму в рублях").assertExists()
            compose.runOnIdle { assertNull(result) }
            val price = compose.onNodeWithContentDescription("Сумма списания")
            price.performScrollTo().performTextReplacement("0")
            price.assertTextContains("0\u00A0₽")
            price.performImeAction()
            compose.waitUntil(5_000) {
                ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
                    ?.isVisible(WindowInsetsCompat.Type.ime()) != true
            }
            submit.performScrollTo().assertIsDisplayed().assertIsEnabled()
                .captureToImage().asAndroidBitmap().let {
                    assertEquals(0xFF552B5B.toInt(), it.getPixel(it.width / 12, it.height / 2))
                }
            submit.performClick()
            compose.runOnIdle {
                assertEquals("YouTube Премиум", result?.service)
                assertEquals("0", result?.amount)
                assertEquals(BillingPeriod.YEAR, result?.period)
                assertEquals(15, result?.date?.dayOfMonth)
            }
            compose.onNodeWithText("Отмена").performScrollTo().performClick()
            compose.runOnIdle { assertTrue(cancelled) }
        } finally {
            TimeZone.setDefault(previousZone)
        }
    }

    @Test
    fun filledPreviewAndMissingHandlerNeverReportSuccess() {
        compose.setContent {
            RecurraTheme {
                TestCreateContent(
                    AddSubscriptionForm("YouTube Premium", "299", LocalDate.of(2026, 11, 4)),
                    {},
                    {},
                    {},
                    {},
                    null,
                    {},
                )
            }
        }
        compose.onNodeWithText("04.11.2026").assertExists()
        compose.onRoot().captureToImage().asAndroidBitmap().let { bitmap ->
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            File(context.cacheDir, "add-subscription-preview.png").outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
        compose.onNodeWithText("Добавить подписку").performScrollTo().performClick()
        compose.onNodeWithText("Новая подписка").assertExists()
        compose.onNodeWithText("Ожидаем подтверждения сохранения.", substring = true).assertDoesNotExist()
    }

    @Test
    fun keyboardAllowsScrollingToActions() {
        compose.setContent { RecurraTheme { TestCreateForm(onCancel = {}) } }
        compose.onNodeWithContentDescription("Сервис").performClick().performTextInput("Тест")
        compose.waitUntil(timeoutMillis = 5_000) {
            ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
                ?.isVisible(WindowInsetsCompat.Type.ime()) == true
        }
        compose.onNodeWithText("Добавить подписку").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Отмена").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun textAndSelectionSurviveActivityRecreation() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { RecurraTheme { TestCreateForm(onCancel = {}) } }
        compose.onNodeWithContentDescription("Сервис").performTextInput("Сервис Test")
        compose
            .onNodeWithContentDescription("Сумма списания")
            .performScrollTo()
            .performTextInput("123")
        compose.onNodeWithText("3 месяца").performScrollTo().performClick()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithContentDescription("Сервис").assertTextContains("Сервис Test")
        compose.onNodeWithContentDescription("Сумма списания").assertTextContains("123\u00A0₽")
        compose.onNodeWithText("3 месяца").assertIsSelected()
    }
}

@Composable
private fun TestCreateForm(onCancel: () -> Unit, onAddSubscription: ((AddSubscriptionForm) -> Unit)? = null) {
    var name by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var period by rememberSaveable { mutableStateOf(BillingPeriod.MONTH) }
    TestCreateContent(
        AddSubscriptionForm(name, amount, date, period), { name = it }, { amount = it },
        { date = it }, { period = it }, onAddSubscription, onCancel,
    )
}

@Composable
private fun TestCreateContent(
    form: AddSubscriptionForm,
    changeTitle: (String) -> Unit,
    changeAmount: (String) -> Unit,
    changeDate: (LocalDate) -> Unit,
    changePeriod: (BillingPeriod) -> Unit,
    onSubmit: ((AddSubscriptionForm) -> Unit)?,
    onCancel: () -> Unit,
) {
    var validated by remember { mutableStateOf(false) }
    val result = SubscriptionValidation.validate(form.service, form.amount, form.date, form.period.toDomainPeriod())
    CreateSubscriptionScreen(
        CreateSubscriptionUiState(
            SubscriptionDraft(form.service, form.amount, form.date, form.period.toDomainPeriod()),
            fieldErrors = if (validated) (result as? ValidationResult.Invalid)?.errors.orEmpty() else emptySet(),
        ),
        onCancel = onCancel,
        onSubmit = {
            validated = true
            if (result is ValidationResult.Valid) onSubmit?.invoke(form)
        },
        onServiceChange = changeTitle,
        onAmountChange = changeAmount,
        onDateChange = changeDate,
        onPeriodSelected = changePeriod,
    )
}
