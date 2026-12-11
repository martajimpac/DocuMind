package com.marta.documind.data.remote

import com.marta.documind.domain.model.Notebook
import com.marta.documind.domain.model.NotebookSource
import com.marta.documind.domain.model.ProcessingErrorReason
import com.marta.documind.domain.model.ProcessingStatus
import kotlin.test.Test
import kotlin.test.assertEquals

/** RF-05 / CA-06: count and total size come from the embedded sources. */
class NotebookDtosTest {

    @Test
    fun `row maps to notebook with source count and total size`() {
        val row = NotebookRow(
            id = "nb-1",
            title = "Annual report",
            createdAt = "2026-11-04T22:21:03.952031+00:00",
            documents = listOf(DocumentRow(1_000), DocumentRow(2_500)),
        )

        assertEquals(
            Notebook(
                id = "nb-1",
                title = "Annual report",
                createdAtEpochMillis = 1_793_830_863_952,
                sourceCount = 2,
                totalSizeBytes = 3_500,
            ),
            row.toNotebook(),
        )
        with(row.toNotebook()) {
            assertEquals(1_793_830_863_952, createdAtEpochMillis)
            assertEquals(2, sourceCount)
            assertEquals(3_500, totalSizeBytes)
        }
    }

    @Test
    fun `row decodes from the PostgREST response`() {
        val json = """[{"id":"nb-2","title":"T","created_at":"2026-11-04T00:00:00+00:00","documents":[{"size_bytes":42}]}]"""

        val notebooks = decodeNotebookRows(json).map { it.toNotebook() }

        assertEquals(listOf(Notebook("nb-2", "T", 1_793_750_400_000, 1, 42)), notebooks)
    }

    /** pdf-processing RF-04, RF-05: each source with its state, oldest first. */
    @Test
    fun `detail row maps sources with their processing state, oldest first`() {
        val json = """[{"id":"nb-3","title":"T","created_at":"2026-11-04T00:00:00+00:00","documents":[
            {"id":"d2","file_name":"b.pdf","size_bytes":2,"created_at":"2026-11-05T00:00:00+00:00","processing_status":"error","error_reason":"too_many_pages"},
            {"id":"d1","file_name":"a.pdf","size_bytes":1,"created_at":"2026-11-04T00:00:00+00:00","processing_status":"ready","error_reason":null},
            {"id":"d3","file_name":"c.pdf","size_bytes":3,"created_at":"2026-11-06T00:00:00+00:00","processing_status":"processing","error_reason":null}
        ]}]"""

        val sources = decodeNotebookRows(json).single().toNotebook().sources

        assertEquals(
            listOf(
                NotebookSource("d1", "a.pdf", 1_793_750_400_000, ProcessingStatus.Ready),
                NotebookSource("d2", "b.pdf", 1_793_836_800_000, ProcessingStatus.Error, ProcessingErrorReason.TooManyPages),
                NotebookSource("d3", "c.pdf", 1_793_923_200_000, ProcessingStatus.Processing),
            ),
            sources,
        )
    }

    @Test
    fun `unknown states are pending and unknown error reasons can be retried`() {
        val json = """[{"id":"nb-4","title":"T","created_at":"2026-11-04T00:00:00+00:00","documents":[
            {"id":"d1","file_name":"a.pdf","size_bytes":1,"created_at":"2026-11-04T00:00:00+00:00","processing_status":"queued"},
            {"id":"d2","file_name":"b.pdf","size_bytes":1,"created_at":"2026-11-05T00:00:00+00:00","processing_status":"error","error_reason":"new_reason"}
        ]}]"""

        val (first, second) = decodeNotebookRows(json).single().toNotebook().sources

        assertEquals(ProcessingStatus.Pending, first.status)
        assertEquals(true, first.inProgress)
        assertEquals(ProcessingErrorReason.Temporary, second.errorReason)
        assertEquals(true, second.canRetry)
    }

    @Test
    fun `list rows have no sources`() {
        val json = """[{"id":"nb-5","title":"T","created_at":"2026-11-04T00:00:00+00:00","documents":[{"size_bytes":42}]}]"""

        assertEquals(emptyList(), decodeNotebookRows(json).single().toNotebook().sources)
    }
}
