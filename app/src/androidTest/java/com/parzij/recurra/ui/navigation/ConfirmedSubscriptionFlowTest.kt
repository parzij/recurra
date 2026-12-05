package com.parzij.recurra.ui.navigation

import com.parzij.recurra.testing.expectedGreeting
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.parzij.recurra.RecurraApp
import com.parzij.recurra.domain.model.RepositoryError
import com.parzij.recurra.testing.UiTestRepositories
import com.parzij.recurra.ui.theme.RecurraTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ConfirmedSubscriptionFlowTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun keepsDraftUntilConfirmationAndUpdatesBothTabsWithoutDuplicateWrites() {
        val gate = CompletableDeferred<Unit>()
        val fixture = UiTestRepositories(emptyList()).apply {
            signInAs("first@example.com", "Первый")
            writeGate = gate
            writeError = RepositoryError.PERMISSION_DENIED
        }
        compose.setContent { RecurraTheme { RecurraApp(fixture.container) } }
        compose.onNodeWithContentDescription("Добавить подписку").performClick()
        compose.onNodeWithContentDescription("Сервис").performTextInput("Новая запись")
        val price = compose.onNodeWithContentDescription("Сумма списания")
        price.performScrollTo().performTextInput("-100")
        price.performImeAction()
        waitForKeyboardToClose()
        compose.onNodeWithContentDescription("Дата списания").performScrollTo().performClick()
        compose.onNode(hasText("15", substring = true) and hasClickAction()).performClick()
        compose.onNodeWithText("Выбрать").performClick()

        val submit = compose.onNodeWithText("Добавить подписку")
        submit.performScrollTo().performClick()
        compose.onNodeWithText("Введите целую сумму в рублях").assertExists()
        compose.runOnIdle { assertEquals(0, fixture.createCalls) }

        for (invalidPrice in listOf("99,50", "99.50", "99,", "99.")) {
            price.performScrollTo().performTextReplacement(invalidPrice)
            price.performImeAction()
            waitForKeyboardToClose()
            submit.performScrollTo().assertIsNotEnabled()
            compose.onNodeWithText("Введите целую сумму в рублях").assertExists()
            compose.runOnIdle { assertEquals(0, fixture.createCalls) }
        }

        price.performScrollTo().performTextReplacement("99")
        price.performImeAction()
        waitForKeyboardToClose()
        submit.performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithText("Новая подписка").assertExists()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Ожидаем подтверждения сохранения.", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        submit.assertIsNotEnabled()
        compose.runOnIdle { assertEquals(1, fixture.createCalls) }

        gate.complete(Unit)
        compose.onNodeWithText("Нет доступа к данным.").assertExists()
        compose.onNodeWithContentDescription("Сервис").assertTextContains("Новая запись")
        price.assertTextContains("99\u00A0₽")
        compose.runOnIdle { fixture.writeError = null }
        submit.performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Новая подписка").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText("Новая запись").assertExists()
        tab("Списания").performClick()
        compose.onNodeWithText("Новая запись").assertExists()
        compose.onAllNodesWithText("99 ₽").assertCountEquals(2)
        compose.runOnIdle { assertEquals(2, fixture.createCalls) }

        compose.onNodeWithText("Новая запись").assertHasNoClickAction()
        tab("Подписки").performClick()
        compose.onNodeWithText("Новая запись").performClick()
        compose.onNodeWithContentDescription("Сервис").assertTextContains("Новая запись")
        price.assertTextContains("99\u00A0₽")
        compose.onNodeWithText("Приостановить").performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Редактировать подписку").fetchSemanticsNodes().isEmpty()
        }
        tab("Списания").performClick()
        compose.onNodeWithText("Списаний пока нет").assertExists()
        tab("Подписки").performClick()
        compose.onNodeWithText("Новая запись").performClick()
        compose.onNodeWithText("Возобновить").assertExists()

        compose.runOnIdle { fixture.signInAs("second@example.com", "Второй") }
        compose.onNodeWithText(expectedGreeting("Второй")).assertExists()
        compose.onNodeWithText("Редактировать подписку").assertDoesNotExist()
        compose.onNodeWithText("Новая запись").assertDoesNotExist()
    }

    private fun waitForKeyboardToClose() {
        compose.waitUntil(5_000) {
            ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
                ?.isVisible(WindowInsetsCompat.Type.ime()) == false
        }
    }

    private fun tab(label: String) = compose.onNode(
        hasText(label) and SemanticsMatcher.expectValue(
            androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab,
        ),
    )
}
