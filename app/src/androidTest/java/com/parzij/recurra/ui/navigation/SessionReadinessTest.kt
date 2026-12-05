package com.parzij.recurra.ui.navigation

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import com.parzij.recurra.testing.expectedGreeting
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.parzij.recurra.RecurraApp
import com.parzij.recurra.testing.UiTestRepositories
import com.parzij.recurra.ui.theme.RecurraTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.Test

class SessionReadinessTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun signedInUidDoesNotOpenProtectedRoutesUntilProfileIsReady() {
        val gate = CompletableDeferred<Unit>()
        val fixture = UiTestRepositories().apply { profileGate = gate }
        compose.setContent { RecurraTheme { RecurraApp(fixture.container) } }
        compose.onNodeWithText("Войти").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Почта").performTextInput("owner@example.com")
        compose.onNodeWithContentDescription("Пароль").performTextInput("test-password")
        compose.onNodeWithContentDescription("Пароль").performImeAction()

        compose.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Загрузка…"),
        ).assertExists()
        compose.onNodeWithContentDescription("Добавить подписку").assertDoesNotExist()
        gate.complete(Unit)
        compose.waitUntil(5_000) {
            compose.onAllNodesWithContentDescription("Добавить подписку").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(expectedGreeting("owner")).assertExists()
    }
}
