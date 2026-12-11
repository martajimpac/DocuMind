package com.marta.documind.ui.screens.register

import androidx.lifecycle.SavedStateHandle
import com.marta.documind.domain.model.AuthError
import com.marta.documind.domain.model.AuthResult
import com.marta.documind.domain.validation.CredentialsValidator
import com.marta.documind.domain.validation.EmailError
import com.marta.documind.domain.validation.PasswordError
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

class RegisterViewModelTest : MainDispatcherTest() {
    private val repository = FakeAuthRepository()
    private val viewModel = RegisterViewModel(SavedStateHandle(), repository, CredentialsValidator())

    private fun fill(email: String = "ana@mail.com", password: String = "password1", confirm: String = password) {
        viewModel.onEmailChange(email)
        viewModel.onPasswordChange(password)
        viewModel.onConfirmPasswordChange(confirm)
    }

    @Test
    fun `invalid email, short password or mismatch send no request (CA-04)`() = runTest {
        fill(email = "ana@mail")
        viewModel.onSubmit()
        assertEquals(EmailError.Invalid, viewModel.uiState.value.emailError)

        fill(password = "1234567")
        viewModel.onSubmit()
        assertEquals(PasswordError.TooShort, viewModel.uiState.value.passwordError)

        fill(confirm = "password2")
        viewModel.onSubmit()
        assertTrue(viewModel.uiState.value.passwordsMismatch)

        advanceUntilIdle()
        assertTrue(repository.signUpCalls.isEmpty())
    }

    @Test
    fun `valid data creates the account and asks to check the email (CA-02)`() = runTest {
        fill(email = " ana@mail.com")
        viewModel.onSubmit()
        advanceUntilIdle()

        assertEquals(listOf("ana@mail.com" to "password1"), repository.signUpCalls)
        val event = viewModel.events.first() as RegisterEvent.ConfirmationSent
        assertEquals("ana@mail.com", event.email)
        assertFalse(viewModel.uiState.value.isLoading)
        assertFalse(viewModel.uiState.value.passwordsMismatch)
    }

    @Test
    fun `the typed email survives process death, the passwords do not`() {
        val savedState = SavedStateHandle()
        RegisterViewModel(savedState, repository, CredentialsValidator()).apply {
            onEmailChange("ana@mail.com")
            onPasswordChange("password1")
        }

        val restored = RegisterViewModel(savedState, repository, CredentialsValidator())

        assertEquals("ana@mail.com", restored.uiState.value.email)
        assertEquals("", restored.uiState.value.password)
    }

    @Test
    fun `server rejection is shown and the form stays filled`() = runTest {
        repository.nextResult = AuthResult.Failure(AuthError.WeakPassword)
        fill()
        viewModel.onSubmit()
        advanceUntilIdle()

        assertEquals(AuthError.WeakPassword, viewModel.uiState.value.error)
        assertEquals("password1", viewModel.uiState.value.confirmPassword)
    }

    @Test
    fun `repeated taps while loading send a single request (CA-09)`() = runTest {
        repository.gate = CompletableDeferred()
        fill()
        viewModel.onSubmit()
        advanceUntilIdle()
        viewModel.onSubmit()
        repository.gate?.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, repository.signUpCalls.size)
    }
}
