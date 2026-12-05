package com.parzij.recurra.ui

import com.parzij.recurra.domain.model.RepositoryError
import com.parzij.recurra.domain.model.SubscriptionStatus
import com.parzij.recurra.domain.model.ValidationError
import com.parzij.recurra.ui.session.UiError
import com.parzij.recurra.ui.subscriptions.CreateSubscriptionViewModel
import com.parzij.recurra.ui.subscriptions.EditSubscriptionViewModel
import com.parzij.recurra.ui.subscriptions.SubscriptionAction
import com.parzij.recurra.ui.subscriptions.SubscriptionSubmission
import kotlinx.coroutines.CompletableDeferred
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
class SubscriptionViewModelsTest {
    private lateinit var fixture: ViewModelFixture

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        fixture = ViewModelFixture()
        fixture.signIn("owner")
        fixture.subscriptions.snapshot("owner").value = listOf(subscription())
    }

    @After
    fun tearDown() {
        fixture.close()
        Dispatchers.resetMain()
    }

    @Test
    fun createRejectsNegativePriceAndWaitsForServerConfirmationDespiteSnapshot() = runTest {
        runCurrent()
        val editor = create()
        editor.changePrice("-2.50")
        editor.submit()
        runCurrent()
        assertEquals(setOf(ValidationError.INVALID_PRICE), editor.uiState.value.fieldErrors)
        assertEquals(0, fixture.subscriptions.creates)

        val gate = CompletableDeferred<Unit>()
        fixture.subscriptions.writeGate = gate
        editor.changePrice("99")
        editor.submit()
        editor.submit()
        runCurrent()
        assertEquals(99L, fixture.session.state.value.subscriptions?.last()?.price)
        assertEquals(SubscriptionSubmission.Saving, editor.uiState.value.submission)
        assertEquals(1, fixture.subscriptions.creates)
        gate.complete(Unit)
        runCurrent()
        val result = (editor.uiState.value.submission as SubscriptionSubmission.Confirmed).result
        assertEquals("generated", result.subscriptionId)
        assertEquals(SubscriptionAction.CREATE, result.action)
        editor.acknowledgeResult(result.sequence + 1)
        assertTrue(editor.uiState.value.submission is SubscriptionSubmission.Confirmed)
        editor.acknowledgeResult(result.sequence)
        editor.acknowledgeResult(result.sequence)
        editor.submit()
        runCurrent()
        assertEquals(SubscriptionSubmission.Finished, editor.uiState.value.submission)
        assertEquals(1, fixture.subscriptions.creates)
    }

    @Test
    fun failedCreateKeepsDraftAndSupportsExplicitRetry() = runTest {
        runCurrent()
        val editor = create()
        fixture.subscriptions.writeFailure = RepositoryError.PERMISSION_DENIED
        editor.submit()
        runCurrent()
        assertEquals("New", editor.uiState.value.draft.title)
        assertEquals(SubscriptionSubmission.Failed(UiError.Repository(RepositoryError.PERMISSION_DENIED)), editor.uiState.value.submission)
        fixture.subscriptions.writeFailure = null
        editor.submit()
        runCurrent()
        assertEquals(2, fixture.subscriptions.creates)
        assertTrue(editor.uiState.value.submission is SubscriptionSubmission.Confirmed)
    }

    @Test
    fun pendingOperationDoesNotLeakSuccessOrDraftIntoNewAccount() = runTest {
        runCurrent()
        val editor = create()
        val gate = CompletableDeferred<Unit>()
        fixture.subscriptions.writeGate = gate
        editor.submit()
        runCurrent()
        fixture.signIn("another")
        runCurrent()
        gate.complete(Unit)
        runCurrent()
        assertEquals("", editor.uiState.value.draft.title)
        assertEquals(SubscriptionSubmission.Failed(UiError.Repository(RepositoryError.SESSION_CHANGED)), editor.uiState.value.submission)
        assertTrue(fixture.subscriptions.snapshot("another").value.isEmpty())
    }

    @Test
    fun editorPreservesDraftAcrossSnapshotsAndFailedSave() = runTest {
        runCurrent()
        val editor = edit()
        runCurrent()
        assertEquals("1200", editor.uiState.value.draft?.price)
        editor.changeTitle("Draft")
        editor.changePrice("2000")
        fixture.subscriptions.snapshot("owner").value = listOf(subscription(price = 500))
        runCurrent()
        assertEquals("2000", editor.uiState.value.draft?.price)
        fixture.subscriptions.writeFailure = RepositoryError.NETWORK_UNAVAILABLE
        editor.save()
        runCurrent()
        assertEquals("Draft", editor.uiState.value.draft?.title)
        assertEquals(SubscriptionSubmission.Failed(UiError.Repository(RepositoryError.NETWORK_UNAVAILABLE)), editor.uiState.value.submission)
        fixture.subscriptions.writeFailure = null
        editor.changePrice("0")
        editor.save()
        runCurrent()
        assertEquals(SubscriptionAction.EDIT, (editor.uiState.value.submission as SubscriptionSubmission.Confirmed).result.action)
        val saved = fixture.subscriptions.snapshot("owner").value.single()
        assertEquals("Draft", saved.title)
        assertEquals(0L, saved.price)
        assertEquals(SubscriptionStatus.ACTIVE, saved.status)
    }

    @Test
    fun pauseResumeAndDeleteAreExclusiveAndPreserveCycle() = runTest {
        runCurrent()
        val editor = edit()
        runCurrent()
        val gate = CompletableDeferred<Unit>()
        fixture.subscriptions.writeGate = gate
        editor.pause()
        editor.delete()
        editor.save()
        runCurrent()
        assertEquals(1, fixture.subscriptions.writes)
        assertEquals(SubscriptionSubmission.Saving, editor.uiState.value.submission)
        gate.complete(Unit)
        runCurrent()
        val pause = (editor.uiState.value.submission as SubscriptionSubmission.Confirmed).result
        assertEquals(SubscriptionAction.PAUSE, pause.action)
        assertEquals(SubscriptionStatus.PAUSED, editor.uiState.value.status)
        editor.acknowledgeResult(pause.sequence)
        editor.resume()
        runCurrent()
        val resume = (editor.uiState.value.submission as SubscriptionSubmission.Confirmed).result
        assertEquals(SubscriptionAction.RESUME, resume.action)
        editor.acknowledgeResult(pause.sequence)
        assertTrue(editor.uiState.value.submission is SubscriptionSubmission.Confirmed)
        editor.acknowledgeResult(resume.sequence)
        assertEquals(january, fixture.subscriptions.snapshot("owner").value.single().firstPaymentDate)
        assertEquals(SubscriptionStatus.ACTIVE, editor.uiState.value.status)
        editor.delete()
        runCurrent()
        val deleted = (editor.uiState.value.submission as SubscriptionSubmission.Confirmed).result
        assertEquals(SubscriptionAction.DELETE, deleted.action)
        assertTrue(fixture.subscriptions.snapshot("owner").value.isEmpty())
        editor.acknowledgeResult(deleted.sequence)
        assertEquals(SubscriptionSubmission.Finished, editor.uiState.value.submission)
    }

    @Test
    fun editorDetectsExternalDeletionAndUsesSeparateStateForAnotherId() = runTest {
        runCurrent()
        val editor = edit()
        runCurrent()
        editor.changeTitle("Private draft")
        fixture.subscriptions.snapshot("owner").value = listOf(subscription("other"))
        runCurrent()
        assertTrue(editor.uiState.value.missing)
        assertEquals("Private draft", editor.uiState.value.draft?.title)
        val other = edit("other")
        runCurrent()
        assertFalse(other.uiState.value.missing)
        assertEquals("other", other.uiState.value.draft?.title)
    }

    private fun create() = fixture.track(CreateSubscriptionViewModel(fixture.subscriptionUseCases, fixture.session)).apply {
        changeTitle("New")
        changePrice("299")
        changeDate(january)
    }

    private fun edit(id: String = "sub") =
        fixture.track(EditSubscriptionViewModel(id, fixture.subscriptionUseCases, fixture.session))
}
