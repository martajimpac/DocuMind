package com.marta.documind.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import com.marta.documind.resources.Res
import com.marta.documind.resources.action_retry
import com.marta.documind.resources.notebook_error_network
import com.marta.documind.resources.preview_file_name
import com.marta.documind.ui.theme.ChatbotTheme
import com.marta.documind.ui.utils.uploadStatusText
import com.marta.documind.ui.theme.Dimens
import com.marta.documind.ui.theme.DocuMindTheme

/**
 * State of a file upload, shared by the library and the notebook detail (SPEC RF-04).
 * Shows a progress bar while [errorMessage] is null; otherwise the error and a retry action.
 * The status line is a live region so screen readers announce changes.
 */
@Composable
fun UploadProgressCard(
    fileName: String,
    statusText: String,
    progress: Float,
    modifier: Modifier = Modifier,
    errorMessage: String? = null,
    retryLabel: String? = null,
    onRetry: (() -> Unit)? = null,
) {
    DmSurfaceCard(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Dimens.space10),
    ) {
        Text(
            text = fileName,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (errorMessage == null) {
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.outline,
            )
            Text(
                text = statusText,
                style = DocuMindTheme.typography.meta,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { liveRegion = LiveRegionMode.Assertive },
                )
                if (retryLabel != null && onRetry != null) {
                    DmTextButton(text = retryLabel, onClick = onRetry)
                }
            }
        }
    }
}

@Preview
@Composable
private fun UploadProgressCardPreview() {
    ChatbotTheme {
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.space12)) {
            val fileName = stringResource(Res.string.preview_file_name)
            UploadProgressCard(fileName = fileName, statusText = uploadStatusText(0.62f), progress = 0.62f)
            UploadProgressCard(
                fileName = fileName,
                statusText = "",
                progress = 0f,
                errorMessage = stringResource(Res.string.notebook_error_network),
                retryLabel = stringResource(Res.string.action_retry),
                onRetry = {},
            )
        }
    }
}
