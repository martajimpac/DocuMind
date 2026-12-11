package com.marta.documind.ui.screens.register

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.input.ImeAction
import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.marta.documind.resources.Res
import com.marta.documind.resources.auth_error_passwords_mismatch
import com.marta.documind.resources.login_password
import com.marta.documind.resources.register_confirm_password
import com.marta.documind.resources.register_email_sent_body
import com.marta.documind.resources.register_email_sent_ok
import com.marta.documind.resources.register_email_sent_title
import com.marta.documind.resources.register_have_account
import com.marta.documind.resources.register_submit
import com.marta.documind.resources.register_subtitle
import com.marta.documind.ui.components.DmPrimaryButton
import com.marta.documind.ui.components.DmTextButton
import com.marta.documind.ui.screens.login.AuthEmailField
import com.marta.documind.ui.screens.login.AuthErrorMessage
import com.marta.documind.ui.screens.login.AuthFormLayout
import com.marta.documind.ui.screens.login.AuthPasswordField
import com.marta.documind.ui.screens.login.passwordErrorText
import com.marta.documind.ui.theme.ChatbotTheme
import com.marta.documind.ui.utils.ObserveAsEvents
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun RegisterScreen(
    onBackToLogin: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RegisterViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Kept across rotation so the confirmation dialog does not disappear.
    var sentToEmail by rememberSaveable { mutableStateOf<String?>(null) }

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is RegisterEvent.ConfirmationSent -> sentToEmail = event.email
        }
    }

    RegisterContent(
        uiState = uiState,
        onEmailChange = viewModel::onEmailChange,
        onPasswordChange = viewModel::onPasswordChange,
        onConfirmPasswordChange = viewModel::onConfirmPasswordChange,
        onSubmit = viewModel::onSubmit,
        onBackToLogin = onBackToLogin,
        modifier = modifier,
    )

    sentToEmail?.let { email ->
        ConfirmationSentDialog(
            email = email,
            onDismiss = {
                sentToEmail = null
                onBackToLogin()
            },
        )
    }
}

@Composable
fun RegisterContent(
    uiState: RegisterUiState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onConfirmPasswordChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onBackToLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabled = !uiState.isLoading
    AuthFormLayout(
        subtitle = stringResource(Res.string.register_subtitle),
        modifier = modifier,
        footer = {
            DmTextButton(text = stringResource(Res.string.register_have_account), onClick = { if (enabled) onBackToLogin() })
        },
    ) {
        AuthEmailField(
            value = uiState.email,
            onValueChange = onEmailChange,
            error = uiState.emailError,
            enabled = enabled,
        )
        AuthPasswordField(
            value = uiState.password,
            onValueChange = onPasswordChange,
            placeholder = stringResource(Res.string.login_password),
            errorText = uiState.passwordError?.let { passwordErrorText(it) },
            enabled = enabled,
            imeAction = ImeAction.Next,
        )
        AuthPasswordField(
            value = uiState.confirmPassword,
            onValueChange = onConfirmPasswordChange,
            placeholder = stringResource(Res.string.register_confirm_password),
            errorText = if (uiState.passwordsMismatch) stringResource(Res.string.auth_error_passwords_mismatch) else null,
            enabled = enabled,
            imeAction = ImeAction.Done,
            onDone = onSubmit,
        )
        AuthErrorMessage(uiState.error)
        DmPrimaryButton(
            text = stringResource(Res.string.register_submit),
            onClick = onSubmit,
            loading = uiState.isLoading,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ConfirmationSentDialog(email: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = stringResource(Res.string.register_email_sent_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            Text(
                text = stringResource(Res.string.register_email_sent_body, email),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            DmTextButton(text = stringResource(Res.string.register_email_sent_ok), onClick = onDismiss)
        },
    )
}

@Preview
@Composable
private fun RegisterContentPreview() {
    ChatbotTheme {
        RegisterContent(RegisterUiState(), {}, {}, {}, {}, {})
    }
}
