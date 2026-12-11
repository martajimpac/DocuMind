package com.marta.documind.ui.screens.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.marta.documind.domain.model.Notebook
import com.marta.documind.domain.model.NotebookSource
import com.marta.documind.domain.model.NotebookError
import com.marta.documind.domain.model.NotebookResult
import com.marta.documind.domain.model.PickedPdf
import com.marta.documind.domain.model.ProcessingStatus
import com.marta.documind.domain.model.UploadStatus
import com.marta.documind.domain.repository.DocumentProcessingRepository
import com.marta.documind.domain.repository.NotebookRepository
import com.marta.documind.domain.validation.PdfValidator
import com.marta.documind.ui.files.PdfPickResult
import com.marta.documind.ui.screens.notebooks.PickError
import com.marta.documind.ui.screens.notebooks.UploadUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

/** pdf-processing PLAN: how often the source states are reloaded while some are in progress. */
val SOURCE_POLL_INTERVAL = 5.seconds

sealed interface NotebookDetailState {
    data object Loading : NotebookDetailState
    data class Loaded(val notebook: Notebook) : NotebookDetailState
    data class Error(val error: NotebookError) : NotebookDetailState
}

data class NotebookDetailUiState(
    val title: String,
    val notebook: NotebookDetailState = NotebookDetailState.Loading,
    val upload: UploadUiState? = null,
    val pickError: PickError? = null,
    val showCancelDialog: Boolean = false,
    /** Sources whose "Retry" request is running (pdf-processing RF-06). */
    val retryingSources: Set<String> = emptySet(),
    /** Sources whose last "Retry" request could not reach the server. */
    val retryFailedSources: Set<String> = emptySet(),
) {
    private val loaded: Notebook? get() = (notebook as? NotebookDetailState.Loaded)?.notebook
    val limitReached: Boolean get() = loaded?.canAddSource == false
    val canAddSource: Boolean get() = loaded?.canAddSource == true && upload?.isRunning != true
    val interceptBack: Boolean get() = upload?.isRunning == true
}

sealed interface NotebookDetailEvent {
    data object Leave : NotebookDetailEvent
}

/**
 * Notebook detail: loads the notebook by id and adds PDF sources to it (SPEC RF-02, RF-04).
 * Shows each source's processing state, reloading it while the screen is visible and some
 * source is in progress, and retries temporary failures (pdf-processing RF-02, RF-05, RF-06).
 * The route arguments arrive through [SavedStateHandle] under their own names.
 */
class NotebookDetailViewModel(
    savedStateHandle: SavedStateHandle,
    private val repository: NotebookRepository,
    private val validator: PdfValidator,
    private val processing: DocumentProcessingRepository,
) : ViewModel() {

    private val notebookId: String = checkNotNull(savedStateHandle["notebookId"])

    private val _uiState = MutableStateFlow(NotebookDetailUiState(title = savedStateHandle["title"] ?: ""))
    val uiState: StateFlow<NotebookDetailUiState> = _uiState.asStateFlow()

    private val _events = Channel<NotebookDetailEvent>(Channel.BUFFERED)
    val events: Flow<NotebookDetailEvent> = _events.receiveAsFlow()

    private var uploadJob: Job? = null
    private var pollJob: Job? = null
    private var screenVisible = false

    // Kept in memory only, for "Retry". Too large for SavedStateHandle.
    private var pendingPdf: PickedPdf? = null

    init {
        load()
    }

    fun onRetryLoad() {
        _uiState.update { it.copy(notebook = NotebookDetailState.Loading) }
        load()
    }

    fun onPdfPicked(result: PdfPickResult) {
        if (!_uiState.value.canAddSource) return
        when (result) {
            is PdfPickResult.Rejected -> _uiState.update { it.copy(pickError = PickError.Invalid(result.error)) }
            PdfPickResult.ReadFailed -> _uiState.update { it.copy(pickError = PickError.ReadFailed) }
            is PdfPickResult.Picked -> {
                val error = validator.validateContent(result.pdf.bytes)
                if (error != null) {
                    _uiState.update { it.copy(pickError = PickError.Invalid(error)) }
                } else {
                    startUpload(result.pdf)
                }
            }
        }
    }

    fun onRetryUpload() {
        val pdf = pendingPdf ?: return
        if (_uiState.value.canAddSource) startUpload(pdf)
    }

    fun onBackPressed() {
        if (_uiState.value.interceptBack) _uiState.update { it.copy(showCancelDialog = true) }
    }

    fun onCancelDialogDismissed() {
        _uiState.update { it.copy(showCancelDialog = false) }
    }

    /** CA-12: the repository removes the partial file when its flow is cancelled. */
    fun onCancelUploadConfirmed() {
        uploadJob?.cancel()
        uploadJob = null
        pendingPdf = null
        _uiState.update { it.copy(upload = null, showCancelDialog = false) }
        viewModelScope.launch { _events.send(NotebookDetailEvent.Leave) }
    }

    /** Called when the screen starts being visible: states are reloaded only while it is. */
    fun onScreenVisible() {
        screenVisible = true
        startPollingIfNeeded()
    }

    fun onScreenHidden() {
        screenVisible = false
        pollJob?.cancel()
        pollJob = null
    }

    fun onRetrySource(sourceId: String) {
        if (sourceId in _uiState.value.retryingSources) return
        _uiState.update {
            it.copy(retryingSources = it.retryingSources + sourceId, retryFailedSources = it.retryFailedSources - sourceId)
        }
        viewModelScope.launch {
            val result = processing.retry(sourceId)
            _uiState.update { current ->
                val retrying = current.retryingSources - sourceId
                when (result) {
                    // The server has put it back to pending; show it at once and follow it.
                    is NotebookResult.Success -> current.copy(
                        retryingSources = retrying,
                        notebook = current.notebook.withSourcePending(sourceId),
                    )
                    is NotebookResult.Failure -> current.copy(
                        retryingSources = retrying,
                        retryFailedSources = current.retryFailedSources + sourceId,
                    )
                }
            }
            startPollingIfNeeded()
        }
    }

    private fun load() {
        viewModelScope.launch { reloadNotebook() }
    }

    private suspend fun reloadNotebook() {
        val state = when (val result = repository.getNotebook(notebookId)) {
            is NotebookResult.Success -> NotebookDetailState.Loaded(result.value)
            is NotebookResult.Failure -> NotebookDetailState.Error(result.error)
        }
        _uiState.update { it.copy(notebook = state) }
        startPollingIfNeeded()
    }

    /** pdf-processing RF-05: reload every [SOURCE_POLL_INTERVAL] while visible and some source is in progress. */
    private fun startPollingIfNeeded() {
        if (!screenVisible || pollJob?.isActive == true) return
        val notebook = (_uiState.value.notebook as? NotebookDetailState.Loaded)?.notebook ?: return
        if (!notebook.hasSourcesInProgress) return
        pollJob = viewModelScope.launch {
            while (true) {
                delay(SOURCE_POLL_INTERVAL)
                // A failed reload keeps the last states on screen and tries again (SPEC, table).
                val result = repository.getNotebook(notebookId) as? NotebookResult.Success ?: continue
                _uiState.update { it.copy(notebook = NotebookDetailState.Loaded(result.value)) }
                if (!result.value.hasSourcesInProgress) break
            }
        }
    }

    private fun wakeBackend() {
        // Nothing is shown if it fails: the source stays pending and the app asks again next time.
        viewModelScope.launch { processing.wake() }
    }

    private fun NotebookDetailState.withSourcePending(sourceId: String): NotebookDetailState {
        val notebook = (this as? NotebookDetailState.Loaded)?.notebook ?: return this
        val sources = notebook.sources.map { source: NotebookSource ->
            if (source.id == sourceId) source.copy(status = ProcessingStatus.Pending, errorReason = null) else source
        }
        return NotebookDetailState.Loaded(notebook.copy(sources = sources))
    }

    private fun startUpload(pdf: PickedPdf) {
        pendingPdf = pdf
        _uiState.update { it.copy(upload = UploadUiState(fileName = pdf.fileName, progress = 0f), pickError = null) }
        uploadJob = viewModelScope.launch {
            repository.addDocument(notebookId, pdf).collect { status ->
                when (status) {
                    is UploadStatus.Progress -> _uiState.update { state ->
                        state.copy(upload = state.upload?.copy(progress = status.fraction))
                    }
                    is UploadStatus.Failure -> {
                        _uiState.update { state -> state.copy(upload = state.upload?.copy(error = status.error)) }
                        // The server is the source of truth for the limit: show it as reached.
                        if (status.error == NotebookError.LimitReached) reloadNotebook()
                    }
                    is UploadStatus.Success -> {
                        pendingPdf = null
                        _uiState.update { it.copy(upload = null, notebook = NotebookDetailState.Loaded(status.value)) }
                        wakeBackend()
                        startPollingIfNeeded()
                    }
                }
            }
        }
    }
}
