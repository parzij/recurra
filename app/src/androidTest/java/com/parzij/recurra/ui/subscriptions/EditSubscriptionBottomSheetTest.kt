package com.parzij.recurra.ui.subscriptions

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.parzij.recurra.testing.captureDeviceScreenshot
import com.parzij.recurra.RecurraApp
import com.parzij.recurra.domain.model.BillingPeriod as DomainBillingPeriod
import com.parzij.recurra.domain.model.RepositoryError
import com.parzij.recurra.testing.UiTestRepositories
import com.parzij.recurra.testing.sampleSubscriptions
import com.parzij.recurra.ui.theme.RecurraTheme
import java.io.File
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class EditSubscriptionBottomSheetTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val title
        get() = compose.onNodeWithText("Редактировать подписку")

    private val service
        get() = compose.onNodeWithContentDescription("Сервис")

    private val amount
        get() = compose.onNodeWithContentDescription("Сумма списания")

    private fun close() {
        compose.onNodeWithContentDescription("Закрыть редактирование").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Редактировать подписку").fetchSemanticsNodes().isEmpty()
        }
    }

    private fun open(name: String) {
        compose.onNodeWithText(name).performScrollTo().performTouchInput { longClick() }
        title.assertExists()
    }

    private fun startHome(): UiTestRepositories {
        val date = LocalDate.of(2026, 11, 1)
        val fixture = UiTestRepositories(sampleSubscriptions(date).map {
            if (it.id == "spotify") it.copy(billingPeriod = DomainBillingPeriod.HALF_YEAR) else it
        })
        fixture.signInAs("owner@example.com")
        compose.activityRule.scenario.onActivity { it.enableEdgeToEdge() }
        compose.setContent { RecurraTheme { RecurraApp(fixture.container) } }
        return fixture
    }

    @Test
    fun selectedIdDraftIsolationAndSaveAllFields() {
        val fixture = startHome()
        compose.onNodeWithText("Spotify").performScrollTo().performClick()
        title.assertExists()
        service.assertTextContains("Spotify")
        amount.assertTextContains("570\u00A0₽")
        compose.onNodeWithText("20.11.2026").assertExists()
        compose.onNodeWithText("6 месяцев").assertIsSelected()
        service.performTextReplacement("Черновик")
        close()
        compose.onNodeWithText("Spotify").assertExists()
        open("Яндекс Плюс")
        service.assertTextContains("Яндекс Плюс")
        amount.assertTextContains("399\u00A0₽")
        close()
        open("Spotify")
        service.assertTextContains("Spotify")
        service.performTextReplacement("Spotify Family")
        amount.performScrollTo().performTextReplacement("799")
        amount.performImeAction()
        compose.waitUntil(5_000) {
            ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
                ?.isVisible(WindowInsetsCompat.Type.ime()) != true
        }
        compose.onNodeWithContentDescription("Дата списания").performScrollTo().performClick()
        compose.onNodeWithText("Выберите дату").assertExists()
        compose.onNode(hasText("15", substring = true) and hasClickAction()).performClick()
        compose.onNodeWithText("Выбрать").performClick()
        compose.onNodeWithText("год").performScrollTo().performClick()
        compose.onNodeWithText("Сохранить изменения").performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Редактировать подписку").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText("Spotify Family").assertExists()
        compose.runOnIdle {
            val saved = fixture.edited
            assertEquals(1, saved.size)
            assertEquals("spotify", saved.single().id)
            assertEquals(799L, saved.single().price)
            assertEquals(DomainBillingPeriod.YEAR, saved.single().billingPeriod)
            assertEquals(LocalDate.of(2026, 11, 15), saved.single().firstPaymentDate)
        }
    }

    @Test
    fun pauseResumeAndDeleteOnlySelectedId() {
        val fixture = startHome()
        open("Okko")
        compose.onNodeWithText("Приостановить").performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Редактировать подписку").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText("Okko").assertExists()
        open("Okko")
        compose.onNodeWithText("Возобновить").performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Редактировать подписку").fetchSemanticsNodes().isEmpty()
        }
        open("Spotify")
        compose.onNodeWithText("Удалить").performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Редактировать подписку").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText("Spotify").assertDoesNotExist()
        compose.onNodeWithText("Okko").assertExists()
        compose.runOnIdle {
            assertEquals(listOf("okko"), fixture.paused)
            assertEquals(listOf("okko"), fixture.resumed)
            assertEquals(listOf("spotify"), fixture.deleted)
        }
    }

    @Test
    fun dismissByBackScrimAndSwipeKeepsOriginal() {
        startHome()
        open("Spotify")
        service.performTextReplacement("Черновик")

        val sheetView = (title.fetchSemanticsNode().root as ViewRootForTest).view
        amount.performScrollTo().performClick()
        compose.waitUntil(5_000) {
            ViewCompat.getRootWindowInsets(sheetView)?.isVisible(WindowInsetsCompat.Type.ime()) == true
        }
        amount.performImeAction()
        compose.waitUntil(5_000) {
            ViewCompat.getRootWindowInsets(sheetView)?.isVisible(WindowInsetsCompat.Type.ime()) == false
        }

        assertTrue(
            InstrumentationRegistry.getInstrumentation().uiAutomation.performGlobalAction(
                android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK
            )
        )
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Редактировать подписку").fetchSemanticsNodes().isEmpty()
        }
        open("Spotify")
        service.assertTextContains("Spotify")
        compose
            .onNode(hasContentDescription("Close sheet", substring = true))
            .performSemanticsAction(SemanticsActions.OnClick) { assertTrue(it()) }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Редактировать подписку").fetchSemanticsNodes().isEmpty()
        }
        open("Spotify")
        compose.onNodeWithText("Редактировать подписку").performTouchInput {
            swipe(center, center + Offset(0f, 800f), durationMillis = 150)
        }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Редактировать подписку").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText("Spotify").assertExists()
    }

    @Test
    fun validationRejectedSaveKeyboardAndPreview() {
        val fixture = startHome()
        compose.runOnIdle { fixture.writeError = RepositoryError.PERMISSION_DENIED }
        open("YouTube Premium")
        compose.waitForIdle()
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        android.os.SystemClock.sleep(250)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.cacheDir, "edit-subscription-sheet.png").outputStream().use {
            captureDeviceScreenshot()
                .compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        service.performTextClearance()
        amount.performScrollTo().performTextReplacement("-100")
        compose.onNodeWithText("Сохранить изменения").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Введите целую сумму в рублях").assertExists()
        compose.runOnIdle { assertTrue(fixture.edited.isEmpty()) }
        service.performScrollTo().performClick().performTextInput("Test")
        compose.waitUntil(5_000) {
            ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
                ?.isVisible(WindowInsetsCompat.Type.ime()) == true
        }
        amount.performScrollTo().performTextReplacement("0")
        amount.assertTextContains("0\u00A0₽")
        compose
            .onNodeWithText("Сохранить изменения")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsEnabled()
            .performClick()
        compose.onNodeWithText("Нет доступа к данным.").assertExists()
        title.assertExists()
        service.assertTextContains("Test")
        compose.runOnIdle { assertTrue(fixture.edited.isEmpty()) }
    }
}
