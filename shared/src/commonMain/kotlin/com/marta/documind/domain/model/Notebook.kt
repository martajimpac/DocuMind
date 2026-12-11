package com.marta.documind.domain.model

/** A notebook of the signed-in user with a summary of its PDF sources. */
data class Notebook(
    val id: String,
    val title: String,
    val createdAtEpochMillis: Long,
    val sourceCount: Int,
    val totalSizeBytes: Long,
    /** Filled only when the notebook is loaded with its sources (detail), oldest first. */
    val sources: List<NotebookSource> = emptyList(),
) {
    val hasSourcesInProgress: Boolean get() = sources.any { it.inProgress }

    val canAddSource: Boolean get() = sourceCount < MAX_SOURCES_PER_NOTEBOOK

    companion object {
        /** SPEC RF-02. The database enforces the same limit. */
        const val MAX_SOURCES_PER_NOTEBOOK = 20
    }
}

/** A PDF source and the state of its processing on the server (pdf-processing SPEC RF-04). */
data class NotebookSource(
    val id: String,
    val fileName: String,
    val createdAtEpochMillis: Long,
    val status: ProcessingStatus,
    /** Set only when [status] is [ProcessingStatus.Error]. */
    val errorReason: ProcessingErrorReason? = null,
) {
    val inProgress: Boolean get() = status == ProcessingStatus.Pending || status == ProcessingStatus.Processing

    /** SPEC RF-06: only temporary failures can be retried; file errors would fail again. */
    val canRetry: Boolean get() = status == ProcessingStatus.Error && errorReason == ProcessingErrorReason.Temporary
}

enum class ProcessingStatus { Pending, Processing, Ready, Error }

enum class ProcessingErrorReason { NoText, TooManyPages, Temporary }

/**
 * A file chosen by the user. The bytes are only read once the size has been checked.
 * [fileName] is never blank: the picker gives a localized default name when the system has none.
 */
class PickedPdf(val fileName: String, val bytes: ByteArray) {
    init {
        require(fileName.isNotBlank()) { "fileName must not be blank" }
    }
}

enum class NotebookError {
    Network,

    /** The notebook already has the maximum number of sources. */
    LimitReached,

    /** The server rejected the file (type or size). */
    InvalidFile,
    Unknown,
}

sealed interface NotebookResult<out T> {
    data class Success<T>(val value: T) : NotebookResult<T>
    data class Failure(val error: NotebookError) : NotebookResult<Nothing>
}

/** Progress of an upload. The flow ends after [Success] or [Failure]. */
sealed interface UploadStatus<out T> {
    /** Sent fraction of the file, from 0 to 1. */
    data class Progress(val fraction: Float) : UploadStatus<Nothing>
    data class Success<T>(val value: T) : UploadStatus<T>
    data class Failure(val error: NotebookError) : UploadStatus<Nothing>
}
