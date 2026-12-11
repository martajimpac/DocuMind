package com.marta.documind.ui.screens.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.marta.documind.domain.model.Notebook
import com.marta.documind.domain.model.NotebookSource
import com.marta.documind.domain.model.ProcessingErrorReason
import com.marta.documind.domain.model.ProcessingStatus
import com.marta.documind.resources.Res
import com.marta.documind.resources.action_retry
import com.marta.documind.resources.detail_add_source
import com.marta.documind.resources.detail_load_error
import com.marta.documind.resources.detail_source_limit
import com.marta.documind.resources.doc_annual_report
import com.marta.documind.resources.meta_separator
import com.marta.documind.resources.notebook_error_network
import com.marta.documind.resources.preview_methods_file
import com.marta.documind.resources.preview_appendix_file
import com.marta.documind.resources.source_error_no_text
import com.marta.documind.resources.source_error_temporary
import com.marta.documind.resources.source_error_too_many_pages
import com.marta.documind.resources.source_status_pending
import com.marta.documind.resources.source_status_processing
import com.marta.documind.resources.source_status_ready
import com.marta.documind.resources.sources_count
import com.marta.documind.ui.components.DmErrorText
import com.marta.documind.ui.components.DmLoadErrorCard
import com.marta.documind.ui.components.DmPrimaryButton
import com.marta.documind.ui.components.DmSurfaceCard
import com.marta.documind.ui.components.DmTextButton
import com.marta.documind.ui.components.UploadProgressCard
import com.marta.documind.ui.screens.notebooks.UploadUiState
import com.marta.documind.ui.theme.ChatbotTheme
import com.marta.documind.ui.theme.Dimens
import com.marta.documind.ui.theme.DocuMindTheme
import com.marta.documind.ui.utils.formatFileSize
import com.marta.documind.ui.utils.message
import com.marta.documind.ui.utils.uploadStatusText
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview

/**
 * Top of the Document tab: the notebook's sources with their processing state and
 * "Add source" (notebooks-documents RF-02, RF-04; pdf-processing RF-05, RF-06).
 * Built from the design system components; the Figma file has no design for it.
 */
@Composable
fun SourcesSection(
    uiState: NotebookDetailUiState,
    onAddSource: () -> Unit,
    onRetryLoad: () -> Unit,
    onRetryUpload: () -> Unit,
    onRetrySource: (sourceId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.space10)) {
        when (val state = uiState.notebook) {
            NotebookDetailState.Loading -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
            is NotebookDetailState.Error -> DmLoadErrorCard(
                message = stringResource(Res.string.detail_load_error),
                onRetry = onRetryLoad,
            )
            is NotebookDetailState.Loaded -> SourcesCard(
                notebook = state.notebook,
                limitReached = uiState.limitReached,
                canAddSource = uiState.canAddSource,
                uploading = uiState.upload?.isRunning == true,
                onAddSource = onAddSource,
                retryingSources = uiState.retryingSources,
                retryFailedSources = uiState.retryFailedSources,
                onRetrySource = onRetrySource,
            )
        }
        uiState.pickError?.let { DmErrorText(it.message()) }
        uiState.upload?.let { upload ->
            UploadProgressCard(
                fileName = upload.fileName,
                statusText = uploadStatusText(upload.progress),
                progress = upload.progress,
                errorMessage = upload.error?.message(),
                retryLabel = stringResource(Res.string.action_retry),
                onRetry = onRetryUpload,
            )
        }
    }
}

@Composable
private fun SourcesCard(
    notebook: Notebook,
    limitReached: Boolean,
    canAddSource: Boolean,
    uploading: Boolean,
    onAddSource: () -> Unit,
    retryingSources: Set<String>,
    retryFailedSources: Set<String>,
    onRetrySource: (String) -> Unit,
) {
    DmSurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Dimens.space12),
    ) {
        Text(
            text = pluralStringResource(Res.plurals.sources_count, notebook.sourceCount, notebook.sourceCount) +
                stringResource(Res.string.meta_separator) + formatFileSize(notebook.totalSizeBytes),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        notebook.sources.forEach { source ->
            SourceRow(
                source = source,
                retrying = source.id in retryingSources,
                retryFailed = source.id in retryFailedSources,
                onRetry = { onRetrySource(source.id) },
            )
        }
        if (limitReached) {
            Text(
                text = stringResource(Res.string.detail_source_limit),
                style = DocuMindTheme.typography.meta,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        } else {
            DmPrimaryButton(
                text = stringResource(Res.string.detail_add_source),
                onClick = onAddSource,
                enabled = canAddSource,
                loading = uploading,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** One source: its name and processing state, with "Retry" for temporary failures (RF-05, RF-06). */
@Composable
private fun SourceRow(
    source: NotebookSource,
    retrying: Boolean,
    retryFailed: Boolean,
    onRetry: () -> Unit,
) {
    val isError = source.status == ProcessingStatus.Error
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Read as one item: "file name, state".
            Column(modifier = Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text(
                    text = source.fileName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                // The state is always text, never only a colour; changes are announced.
                Text(
                    text = sourceStatusText(source),
                    style = DocuMindTheme.typography.meta,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (source.canRetry) {
                if (retrying) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(Dimens.iconS),
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = Dimens.hairline * 2,
                    )
                } else {
                    DmTextButton(text = stringResource(Res.string.action_retry), onClick = onRetry)
                }
            }
        }
        if (retryFailed) DmErrorText(stringResource(Res.string.notebook_error_network))
    }
}

@Composable
private fun sourceStatusText(source: NotebookSource): String = stringResource(
    when (source.status) {
        ProcessingStatus.Pending -> Res.string.source_status_pending
        ProcessingStatus.Processing -> Res.string.source_status_processing
        ProcessingStatus.Ready -> Res.string.source_status_ready
        ProcessingStatus.Error -> when (source.errorReason) {
            ProcessingErrorReason.NoText -> Res.string.source_error_no_text
            ProcessingErrorReason.TooManyPages -> Res.string.source_error_too_many_pages
            ProcessingErrorReason.Temporary, null -> Res.string.source_error_temporary
        }
    },
)

@Preview
@Composable
private fun SourcesSectionPreview() {
    ChatbotTheme {
        val title = stringResource(Res.string.doc_annual_report)
        SourcesSection(
            uiState = NotebookDetailUiState(
                title = title,
                notebook = NotebookDetailState.Loaded(
                    Notebook(
                        id = "1",
                        title = title,
                        createdAtEpochMillis = 0,
                        sourceCount = 3,
                        totalSizeBytes = 3_355_443,
                        sources = listOf(
                            NotebookSource("a", title, 0, ProcessingStatus.Ready),
                            NotebookSource("b", stringResource(Res.string.preview_methods_file), 0, ProcessingStatus.Processing),
                            NotebookSource(
                                "c",
                                stringResource(Res.string.preview_appendix_file),
                                0,
                                ProcessingStatus.Error,
                                ProcessingErrorReason.Temporary,
                            ),
                        ),
                    ),
                ),
                upload = UploadUiState(fileName = stringResource(Res.string.preview_appendix_file), progress = 0.3f),
                retryFailedSources = setOf("c"),
            ),
            onAddSource = {},
            onRetryLoad = {},
            onRetryUpload = {},
            onRetrySource = {},
        )
    }
}
