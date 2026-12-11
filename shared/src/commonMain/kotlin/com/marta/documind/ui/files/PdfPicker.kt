package com.marta.documind.ui.files

import androidx.compose.runtime.Composable
import com.marta.documind.domain.model.PickedPdf
import com.marta.documind.domain.validation.PdfError
import com.marta.documind.resources.Res
import com.marta.documind.resources.pdf_default_file_name
import org.jetbrains.compose.resources.stringResource

sealed interface PdfPickResult {
    class Picked(val pdf: PickedPdf) : PdfPickResult

    /** Rejected from the file metadata, before its bytes were read (for example, too large). */
    data class Rejected(val error: PdfError) : PdfPickResult

    /** The file could not be read from the device. */
    data object ReadFailed : PdfPickResult
}

/**
 * Returns a function that opens the system file picker filtered to PDF. [onResult] is not
 * called when the user cancels the picker. No storage permission is needed.
 */
@Composable
expect fun rememberPdfPicker(onResult: (PdfPickResult) -> Unit): () -> Unit

/** Localized name for a picked file whose name the system does not provide. */
@Composable
internal fun defaultPdfFileName(): String = stringResource(Res.string.pdf_default_file_name)

/** Builds the picked file, using [defaultName] when the system gives no usable name. */
internal fun pickedPdf(name: String?, bytes: ByteArray, defaultName: String): PickedPdf =
    PickedPdf(fileName = name?.takeIf { it.isNotBlank() } ?: defaultName, bytes = bytes)
