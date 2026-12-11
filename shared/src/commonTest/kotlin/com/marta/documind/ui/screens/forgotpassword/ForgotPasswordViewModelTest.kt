package com.marta.documind.ui.screens.forgotpassword

import androidx.lifecycle.SavedStateHandle
import com.marta.documind.domain.model.AuthError
import com.marta.documind.domain.model.AuthResult
import com.marta.documind.domain.validation.CredentialsValidator
import com.marta.documind.domain.validation.EmailError
import com.marta.documind.testing.FakeAuthRepository
import com.marta.documind.testing.MainDispatcherTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.Test

class ForgotPasswordViewModelTest : MainDispatcherTest() {
    private val repository = FakeAuthRepository()

    private fun viewModel(email: String? = null) = ForgotPasswordViewModel(
        SavedStateHandle(if (email == null) emptyMap() else mapOf("email" to email)),
        repository,
        CredentialsValidator(),
    )

    @Test
    fun `email is prefilled from the navigation argument (CA-14)`() {
        assertEquals("ana@mail.com", viewModel("ana@mail.com").uiState.value.email)
    }

    @Test
    fun `the typed email survives process death`() {
        val savedState = SavedStateHandle(mapOf("email" to "ana@mail.com"))
        ForgotPasswordViewModel(savedState, repository, CredentialsValidator()).onEmailChange("eva@mail.com")

        val restored = ForgotPasswordViewModel(savedState, repository, CredentialsValidator())

        assertEquals("eva@mail.com", restored.uiState.value.email)
    }

    @Test
    fun `invalid email sends no request`() = runTest {
        val viewModel = viewModel()
        viewModel.onEmailChange("ana@mail")
        viewModel.onSubmit()
        advanceUntilIdle()

        assertEquals(EmailError.Invalid, viewModel.uiState.value.emailError)
        assertTrue(repository.resetRequests.isEmpty())
    }

    @Test
    fun `valid email sends the trimmed address and reports the link as sent (CA-15)`() = runTest {
        val viewModel = viewModel()
        viewModel.onEmailChange(" ana@mail.com ")
        viewModel.onSubmit()
        advanceUntilIdle()

        assertEquals(listOf("ana@mail.com"), repository.resetRequests)
        assertEquals(ForgotPasswordEvent.LinkSent, viewModel.events.first())
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `request error is shown`() = runTest {
        repository.resetResult = AuthResult.Failure(AuthError.RateLimited)
        val viewModel = viewModel("ana@mail.com")
        viewModel.onSubmit()
        advanceUntilIdle()

        assertEquals(AuthError.RateLimited, viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `repeated taps while loading send a single request`() = runTest {
        repository.gate = CompletableDeferred()
        val viewModel = viewModel("ana@mail.com")
        viewModel.onSubmit()
        advanceUntilIdle()
        viewModel.onSubmit()
        repository.gate?.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, repository.resetRequests.size)
    }
}
