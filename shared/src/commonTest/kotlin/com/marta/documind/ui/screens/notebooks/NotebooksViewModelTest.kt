package com.marta.documind.ui.screens.notebooks

import com.marta.documind.domain.model.NotebookError
import com.marta.documind.domain.model.NotebookResult
import com.marta.documind.domain.model.UploadStatus
import com.marta.documind.domain.validation.PdfError
import com.marta.documind.domain.validation.PdfValidator
import com.marta.documind.testing.FakeDocumentProcessingRepository
import com.marta.documind.testing.FakeNotebookRepository
import com.marta.documind.testing.MainDispatcherTest
import com.marta.documind.testing.notebook
import com.marta.documind.testing.pdf
import com.marta.documind.ui.files.PdfPickResult
import com.marta.documind.domain.model.PickedPdf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotebooksViewModelTest : MainDispatcherTest() {

    private val repository = FakeNotebookRepository()

    private val processing = FakeDocumentProcessingRepository()

    private fun createViewModel() = NotebooksViewModel(repository, PdfValidator(), processing)

    // --- Processing (pdf-processing RF-02, RF-03) ---

    @Test
    fun `opening the app asks the backend to process pending sources`() = runTest {
        createViewModel()
        advanceUntilIdle()

        assertEquals(1, processing.wakeCalls)
    }

    @Test
    fun `creating a notebook asks the backend to process its source`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onPdfPicked(PdfPickResult.Picked(pdf()))
        advanceUntilIdle()

        assertEquals(2, processing.wakeCalls)
    }

    @Test
    fun `a backend that cannot be reached changes nothing on screen`() = runTest {
        processing.wakeResult = NotebookResult.Failure(NotebookError.Network)
        repository.notebooks = NotebookResult.Success(listOf(notebook("a")))
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(NotebookListState.Content(listOf(notebook("a"))), viewModel.uiState.value.list)
    }

    // --- List (RF-05, RF-06) ---

    @Test
    fun `shows the notebooks in the order the repository returns them (CA-06)`() = runTest {
        repository.notebooks = NotebookResult.Success(listOf(notebook("c"), notebook("b"), notebook("a")))
        val viewModel = createViewModel()
        assertEquals(NotebookListState.Loading, viewModel.uiState.value.list)

        advanceUntilIdle()

        assertEquals(NotebookListState.Content(listOf(notebook("c"), notebook("b"), notebook("a"))), viewModel.uiState.value.list)
    }

    @Test
    fun `no notebooks shows the empty state (CA-07)`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        assertEquals(NotebookListState.Empty, viewModel.uiState.value.list)
    }

    @Test
    fun `a failed load shows the error and retry loads again (CA-04)`() = runTest {
        repository.notebooks = NotebookResult.Failure(NotebookError.Network)
        val viewModel = createViewModel()
        advanceUntilIdle()
        assertEquals(NotebookListState.Error(NotebookError.Network), viewModel.uiState.value.list)

        repository.notebooks = NotebookResult.Success(listOf(notebook("a")))
        viewModel.onRetryLoad()
        advanceUntilIdle()

        assertEquals(NotebookListState.Content(listOf(notebook("a"))), viewModel.uiState.value.list)
    }

    @Test
    fun `refreshing keeps the current list visible until the new one arrives`() = runTest {
        repository.notebooks = NotebookResult.Success(listOf(notebook("a")))
        val viewModel = createViewModel()
        advanceUntilIdle()

        repository.listGate = CompletableDeferred()
        repository.notebooks = NotebookResult.Success(listOf(notebook("b"), notebook("a")))
        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(NotebookListState.Content(listOf(notebook("a"))), viewModel.uiState.value.list)

        repository.listGate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(NotebookListState.Content(listOf(notebook("b"), notebook("a"))), viewModel.uiState.value.list)
    }

    @Test
    fun `retrying while a load is still running cancels the old one`() = runTest {
        repository.listGate = CompletableDeferred()
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onRetryLoad()
        advanceUntilIdle()
        assertEquals(1, repository.cancelledLists)

        repository.notebooks = NotebookResult.Success(listOf(notebook("a")))
        repository.listGate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(2, repository.listCalls)
        assertEquals(NotebookListState.Content(listOf(notebook("a"))), viewModel.uiState.value.list)
    }

    // --- Create (RF-01, RF-03, RF-04) ---

    @Test
    fun `a valid pdf shows progress, then opens the new notebook and adds it first (CA-01)`() = runTest {
        repository.notebooks = NotebookResult.Success(listOf(notebook("old")))
        repository.nextUploadResult = UploadStatus.Success(notebook("new", title = "Report"))
        repository.uploadGate = CompletableDeferred()
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onPdfPicked(PdfPickResult.Picked(pdf("Report.pdf")))
        advanceUntilIdle()
        val upload = viewModel.uiState.value.upload
        assertEquals(UploadUiState(fileName = "Report.pdf", progress = 0.5f), upload)
        assertEquals("Report.pdf", upload?.fileName)
        assertEquals(0.5f, upload?.progress)
        assertFalse(viewModel.uiState.value.canStartUpload)

        repository.uploadGate!!.complete(Unit)
        advanceUntilIdle()

        val event = viewModel.events.first() as NotebooksEvent.OpenNotebook
        assertEquals("new", event.id)
        assertEquals("Report", event.title)
        assertNull(viewModel.uiState.value.upload)
        assertTrue(viewModel.uiState.value.canStartUpload)
        assertEquals(
            NotebookListState.Content(listOf(notebook("new", title = "Report"), notebook("old"))),
            viewModel.uiState.value.list,
        )
    }

    @Test
    fun `a file that is not a pdf is rejected without uploading (CA-03)`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onPdfPicked(PdfPickResult.Picked(PickedPdf("fake.pdf", "hello".encodeToByteArray())))
        advanceUntilIdle()

        assertEquals(PickError.Invalid(PdfError.NotPdf), viewModel.uiState.value.pickError)
        assertTrue(repository.createCalls.isEmpty())
    }

    @Test
    fun `a file rejected by the picker shows the reason (CA-03)`() = runTest {
        val viewModel = createViewModel()
        viewModel.onPdfPicked(PdfPickResult.Rejected(PdfError.TooLarge))
        assertEquals(PickError.Invalid(PdfError.TooLarge), viewModel.uiState.value.pickError)

        viewModel.onPdfPicked(PdfPickResult.ReadFailed)
        assertEquals(PickError.ReadFailed, viewModel.uiState.value.pickError)
        assertTrue(repository.createCalls.isEmpty())
    }

    @Test
    fun `picking again while an upload runs starts nothing (CA-05)`() = runTest {
        repository.uploadGate = CompletableDeferred()
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onPdfPicked(PdfPickResult.Picked(pdf("one.pdf")))
        viewModel.onPdfPicked(PdfPickResult.Picked(pdf("two.pdf")))
        advanceUntilIdle()

        assertEquals(listOf("one.pdf"), repository.createCalls.map { it.fileName })
    }

    @Test
    fun `a failed upload shows the error and retry uploads the same file again (CA-04)`() = runTest {
        repository.nextUploadResult = UploadStatus.Failure(NotebookError.Network)
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onPdfPicked(PdfPickResult.Picked(pdf("Report.pdf")))
        advanceUntilIdle()
        assertEquals(
            UploadUiState(fileName = "Report.pdf", progress = 0.5f, error = NotebookError.Network),
            viewModel.uiState.value.upload,
        )
        assertTrue(viewModel.uiState.value.canStartUpload)

        repository.nextUploadResult = UploadStatus.Success(notebook("new"))
        viewModel.onRetryUpload()
        advanceUntilIdle()

        assertEquals(2, repository.createCalls.size)
        assertEquals(NotebooksEvent.OpenNotebook("new", "Notebook new"), viewModel.events.first())
        assertNull(viewModel.uiState.value.upload)
    }

    @Test
    fun `retry does nothing after a successful upload`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.onPdfPicked(PdfPickResult.Picked(pdf("Report.pdf")))
        advanceUntilIdle()

        viewModel.onRetryUpload()
        advanceUntilIdle()

        assertEquals(1, repository.createCalls.size)
        assertNull(viewModel.uiState.value.upload)
    }

    // --- Back during an upload (CA-12) ---

    @Test
    fun `back during an upload asks first and No keeps the upload`() = runTest {
        repository.uploadGate = CompletableDeferred()
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.onPdfPicked(PdfPickResult.Picked(pdf()))
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.interceptBack)
        viewModel.onBackPressed()
        assertTrue(viewModel.uiState.value.showCancelDialog)

        viewModel.onCancelDialogDismissed()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.showCancelDialog)
        assertEquals(0, repository.cancelledUploads)

        repository.uploadGate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(NotebooksEvent.OpenNotebook("new", "Notebook new"), viewModel.events.first())
    }

    @Test
    fun `confirming the cancel stops the upload, adds nothing and leaves the screen`() = runTest {
        repository.uploadGate = CompletableDeferred()
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.onPdfPicked(PdfPickResult.Picked(pdf()))
        advanceUntilIdle()

        viewModel.onBackPressed()
        viewModel.onCancelUploadConfirmed()
        advanceUntilIdle()

        assertEquals(1, repository.cancelledUploads)
        assertNull(viewModel.uiState.value.upload)
        assertFalse(viewModel.uiState.value.showCancelDialog)
        assertEquals(NotebookListState.Empty, viewModel.uiState.value.list)
        assertEquals(NotebooksEvent.Leave, viewModel.events.first())
    }

    @Test
    fun `back is not intercepted when no upload is running`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.interceptBack)
    }
}
