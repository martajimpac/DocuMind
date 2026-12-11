package com.marta.documind.data.remote

import com.marta.documind.domain.model.Notebook
import com.marta.documind.domain.model.NotebookSource
import com.marta.documind.domain.model.ProcessingErrorReason
import com.marta.documind.domain.model.ProcessingStatus
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** Columns selected for the notebook list. The sources are embedded by PostgREST. */
const val NOTEBOOK_COLUMNS = "id,title,created_at,documents(size_bytes)"

/** Columns for the notebook detail: also each source with its processing state. */
const val NOTEBOOK_DETAIL_COLUMNS =
    "id,title,created_at,documents(id,file_name,size_bytes,created_at,processing_status,error_reason)"

@Serializable
data class NotebookRow(
    val id: String,
    val title: String,
    @SerialName("created_at") val createdAt: String,
    val documents: List<DocumentRow> = emptyList(),
)

/** A source. Only [sizeBytes] is selected for the list; the rest come with the detail columns. */
@Serializable
data class DocumentRow(
    @SerialName("size_bytes") val sizeBytes: Long,
    val id: String? = null,
    @SerialName("file_name") val fileName: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("processing_status") val processingStatus: String? = null,
    @SerialName("error_reason") val errorReason: String? = null,
)

@OptIn(ExperimentalTime::class)
fun NotebookRow.toNotebook(): Notebook = Notebook(
    id = id,
    title = title,
    createdAtEpochMillis = Instant.parse(createdAt).toEpochMilliseconds(),
    sourceCount = documents.size,
    totalSizeBytes = documents.sumOf { it.sizeBytes },
    sources = documents.mapNotNull { it.toSource() }
        .sortedWith(compareBy<NotebookSource> { it.createdAtEpochMillis }.thenBy { it.id }),
)

@OptIn(ExperimentalTime::class)
private fun DocumentRow.toSource(): NotebookSource? {
    if (id == null || fileName == null || createdAt == null) return null
    val status = processingStatus.toProcessingStatus()
    return NotebookSource(
        id = id,
        fileName = fileName,
        createdAtEpochMillis = Instant.parse(createdAt).toEpochMilliseconds(),
        status = status,
        errorReason = if (status == ProcessingStatus.Error) errorReason.toErrorReason() else null,
    )
}

/** An unknown value (for example from a newer server) is shown as pending (PLAN "Datos y contratos"). */
private fun String?.toProcessingStatus(): ProcessingStatus = when (this) {
    "processing" -> ProcessingStatus.Processing
    "ready" -> ProcessingStatus.Ready
    "error" -> ProcessingStatus.Error
    else -> ProcessingStatus.Pending
}

/** An unknown reason is treated as temporary, so the user can still retry. */
private fun String?.toErrorReason(): ProcessingErrorReason = when (this) {
    "no_text" -> ProcessingErrorReason.NoText
    "too_many_pages" -> ProcessingErrorReason.TooManyPages
    else -> ProcessingErrorReason.Temporary
}

private val json = Json { ignoreUnknownKeys = true }

fun decodeNotebookRows(body: String): List<NotebookRow> = json.decodeFromString(body)
