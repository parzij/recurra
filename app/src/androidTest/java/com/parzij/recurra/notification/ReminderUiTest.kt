package com.parzij.recurra.notification

import androidx.compose.ui.test.SemanticsMatcher
import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.core.content.ContextCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.parzij.recurra.MainActivity
import com.parzij.recurra.domain.model.ReminderType
import com.parzij.recurra.domain.model.SubscriptionReminder
import com.parzij.recurra.testing.TestRecurraApplication
import com.parzij.recurra.testing.UiTestRepositories
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Rule
import org.junit.rules.RuleChain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.Test

class ReminderUiTest {
    private val compose = createEmptyComposeRule()
    private var scenario: ActivityScenario<MainActivity>? = null

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(object : TestWatcher() {
        override fun finished(description: Description) {
            val app = ApplicationProvider.getApplicationContext<TestRecurraApplication>()
            try {
                scenario?.close()
            } finally {
                NotificationHelper(app).reconcile(null)
                app.fixture = UiTestRepositories()
            }
        }
    }).around(compose)

    @Test
    fun profileSettingsPersistAndNotificationOpensOnlyForItsOwner() {
        val app = ApplicationProvider.getApplicationContext<TestRecurraApplication>()
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val fixture = UiTestRepositories(reminderContext = app).apply { signInAs("reminder@example.test", "Мария") }
        app.fixture = fixture
        val helper = NotificationHelper(app)
        helper.createChannel()
        val activity = ActivityScenario.launch(MainActivity::class.java).also { scenario = it }
        tab("Профиль").performClick()
        compose.onNodeWithText("Уведомления", substring = false).performScrollTo().assertIsDisplayed()
        val enable = compose.onNodeWithContentDescription("Уведомления о подписках")
        val threeDays = compose.onNodeWithContentDescription("За 3 дня до списания")
        val oneDay = compose.onNodeWithContentDescription("За 1 день до списания")
        enable.performScrollTo().assertIsOff()
        threeDays.assertIsOn()
        oneDay.assertIsOn()

        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                app, Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            compose.onNodeWithText("Уведомления заблокированы в настройках Android.").assertExists()
            enable.performClick()
            compose.waitUntil(7_000) {
                automation.rootInActiveWindow
                    ?.findAccessibilityNodeInfosByViewId("com.android.permissioncontroller:id/permission_deny_button")
                    ?.firstOrNull()
                    ?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
            }
            enable.assertIsOff()
            automation.grantRuntimePermission(app.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }

        enable.performScrollTo().performClick()
        awaitToggle(enable, ToggleableState.On)
        threeDays.performScrollTo().performClick()
        awaitToggle(threeDays, ToggleableState.Off)
        activity.recreate()
        enable.performScrollTo().assertIsOn()
        threeDays.assertIsOff()
        oneDay.assertIsOn()

        val payment = SubscriptionReminder(
            "spotify", "Spotify", 570, LocalDate.now().plusDays(1), ReminderType.ONE_DAY, 1,
        )
        val manager = app.getSystemService(NotificationManager::class.java)
        assertTrue(helper.publish("reminder@example.test", payment, alreadyDelivered = false))
        val tag = reminderTag("reminder@example.test", payment)
        compose.waitUntil(7_000) { manager.activeNotifications.any { it.tag == tag } }
        val shown = manager.activeNotifications.single { it.tag == tag }.notification
        assertEquals(Notification.VISIBILITY_PRIVATE, shown.visibility)
        assertEquals("Spotify — продление завтра", shown.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertTrue(shown.extras.getCharSequence(Notification.EXTRA_TEXT).toString().contains("570 ₽"))
        assertTrue((shown.flags and Notification.FLAG_AUTO_CANCEL) != 0)
        shown.contentIntent.send()
        compose.onNodeWithText("Редактировать подписку").assertExists()
        compose.onNodeWithContentDescription("Сервис").assertTextContains("Spotify")
        compose.onNodeWithContentDescription("Закрыть редактирование").performClick()

        activity.onActivity { activity ->
            activity.startActivity(
                Intent(activity, MainActivity::class.java)
                    .setAction(ReminderDestination.ACTION)
                    .putExtra(ReminderDestination.UID, "other@example.test")
                    .putExtra(ReminderDestination.SUBSCRIPTION, "spotify")
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            )
        }
        compose.onNodeWithText("Редактировать подписку").assertDoesNotExist()
        tab("Подписки").assertIsSelected()
    }

    @Test
    fun coldIntentWaitsForProfileAndMissingSubscriptionFallsBackToHome() {
        val app = ApplicationProvider.getApplicationContext<TestRecurraApplication>()
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val fixture = UiTestRepositories().apply {
            signInAs("cold@example.test", "Мария")
            profileGate = gate
        }
        app.fixture = fixture
        val intent = Intent(app, MainActivity::class.java)
            .setAction(ReminderDestination.ACTION)
            .putExtra(ReminderDestination.UID, "cold@example.test")
            .putExtra(ReminderDestination.SUBSCRIPTION, "deleted")
        scenario = ActivityScenario.launch<MainActivity>(intent)
        compose.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Загрузка…"),
        ).assertExists()
        compose.onNodeWithText("Редактировать подписку").assertDoesNotExist()
        gate.complete(Unit)
        tab("Подписки").assertIsSelected()
        compose.onNodeWithText("Редактировать подписку").assertDoesNotExist()
    }

    private fun awaitToggle(node: SemanticsNodeInteraction, target: ToggleableState) {
        compose.waitUntil(7_000) {
            node.fetchSemanticsNode().config[SemanticsProperties.ToggleableState] == target
        }
    }

    private fun tab(label: String) =
        compose.onNode(hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
}
