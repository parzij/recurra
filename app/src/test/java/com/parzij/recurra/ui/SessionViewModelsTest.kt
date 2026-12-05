package com.parzij.recurra.ui

import com.parzij.recurra.domain.model.BillingPeriod
import com.parzij.recurra.domain.model.RepositoryError
import com.parzij.recurra.domain.model.SubscriptionStatus
import com.parzij.recurra.ui.home.HomeViewModel
import com.parzij.recurra.ui.payments.PaymentsViewModel
import com.parzij.recurra.ui.profile.ProfileViewModel
import com.parzij.recurra.ui.session.UiError
import com.parzij.recurra.ui.session.asRubleText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SessionViewModelsTest {
    private lateinit var fixture: ViewModelFixture

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        fixture = ViewModelFixture()
    }

    @After
    fun tearDown() {
        fixture.close()
        Dispatchers.resetMain()
    }

    @Test
    fun screensUseOneObservationAndRecalculateAfterSnapshotsAndDateChange() = runTest {
        var date = january
        val home = fixture.track(HomeViewModel(fixture.session, { date }))
        val payments = fixture.track(PaymentsViewModel(fixture.session, { date }))
        val profile = fixture.track(ProfileViewModel(fixture.session))
        fixture.signIn("owner", "Dana")
        fixture.subscriptions.snapshot("owner").value = listOf(
            subscription("annual"),
            subscription("paused", status = SubscriptionStatus.PAUSED),
        )
        runCurrent()
        assertEquals(1, fixture.subscriptions.starts)
        assertEquals(listOf("annual", "paused"), home.uiState.value.subscriptions.map { it.id })
        assertEquals(1, home.uiState.value.activeSubscriptionCount)
        assertEquals(100L.asRubleText(), home.uiState.value.statistics?.monthlyExpenses)
        assertEquals(1200L.asRubleText(), home.uiState.value.statistics?.yearlyExpenses)
        assertEquals("annual", home.uiState.value.nextPayment?.subscriptionId)
        assertEquals(1200L.asRubleText(), payments.uiState.value.monthlyTotal)
        assertEquals(1, payments.uiState.value.paymentCount)
        assertEquals("Dana", profile.uiState.value.userName)
        assertEquals("owner@example.test", profile.uiState.value.email)
        assertEquals(2, profile.uiState.value.subscriptionCount)

        fixture.subscriptions.snapshot("owner").value += subscription("monthly", 200, BillingPeriod.MONTH)
        runCurrent()
        assertEquals(300L.asRubleText(), home.uiState.value.statistics?.monthlyExpenses)
        assertEquals(3600L.asRubleText(), home.uiState.value.statistics?.yearlyExpenses)
        assertEquals(3, profile.uiState.value.subscriptionCount)
        assertEquals(2, payments.uiState.value.paymentCount)
        val januaryPayment = payments.uiState.value.payments.last().id
        date = january.plusDays(1)
        home.refreshDate()
        payments.refreshDate()
        runCurrent()
        assertEquals("monthly", home.uiState.value.nextPayment?.subscriptionId)
        assertEquals(200L.asRubleText(), payments.uiState.value.monthlyTotal)
        assertEquals(1, payments.uiState.value.paymentCount)
        assertNotEquals(januaryPayment, payments.uiState.value.payments.single().id)
        assertEquals(1, fixture.subscriptions.starts)
    }

    @Test
    fun clearingAndSwitchingUidCancelsListenersAndResubscribes() = runTest {
        val home = fixture.track(HomeViewModel(fixture.session, { january }))
        fixture.signIn("first")
        fixture.subscriptions.snapshot("first").value = listOf(subscription("first-only"))
        runCurrent()
        assertEquals("first-only", home.uiState.value.subscriptions.single().id)
        fixture.signIn("second")
        fixture.subscriptions.snapshot("second").value = listOf(subscription("second-only"))
        runCurrent()
        fixture.subscriptions.snapshot("first").value += subscription("old-update")
        runCurrent()
        assertEquals("second-only", home.uiState.value.subscriptions.single().id)
        assertEquals(2, fixture.subscriptions.starts)
        assertEquals(1, fixture.subscriptions.stops)

        fixture.root.signOut()
        runCurrent()
        assertTrue(home.uiState.value.subscriptions.isEmpty())
        assertNull(home.uiState.value.statistics)
        assertEquals(2, fixture.subscriptions.stops)
        fixture.signIn("first")
        runCurrent()
        assertEquals("first", home.uiState.value.userName)
        assertEquals(3, fixture.subscriptions.starts)
    }

    @Test
    fun exposesObservationFailureAndSharedRetryRestoresData() = runTest {
        val home = fixture.track(HomeViewModel(fixture.session, { january }))
        val payments = fixture.track(PaymentsViewModel(fixture.session, { january }))
        fixture.subscriptions.readFailure = RepositoryError.PERMISSION_DENIED
        fixture.signIn("owner")
        runCurrent()
        assertEquals(UiError.Repository(RepositoryError.PERMISSION_DENIED), home.uiState.value.error)
        assertNull(payments.uiState.value.monthlyTotal)
        fixture.subscriptions.readFailure = null
        fixture.subscriptions.snapshot("owner").value = listOf(subscription())
        home.retry()
        runCurrent()
        assertEquals(1, payments.uiState.value.paymentCount)
        assertNull(home.uiState.value.error)
        assertEquals(2, fixture.subscriptions.starts)
    }

    @Test
    fun reportsFinancialOverflowWithoutCancellingScreenObservation() = runTest {
        val home = fixture.track(HomeViewModel(fixture.session, { january }))
        val payments = fixture.track(PaymentsViewModel(fixture.session, { january }))
        fixture.signIn("owner")
        fixture.subscriptions.snapshot("owner").value =
            listOf(subscription("a", Long.MAX_VALUE), subscription("b", 1))
        runCurrent()
        assertEquals(UiError.FinancialOverflow, home.uiState.value.error)
        assertEquals(UiError.FinancialOverflow, payments.uiState.value.error)
        assertEquals(2, payments.uiState.value.payments.size)
        fixture.subscriptions.snapshot("owner").value = emptyList()
        runCurrent()
        assertNull(home.uiState.value.error)
        assertEquals(0L.asRubleText(), payments.uiState.value.monthlyTotal)
    }
}
