package com.marta.documind.ui.files

import kotlin.test.Test
import kotlin.test.assertEquals

class PickedPdfTest {

    private val bytes = "%PDF-1.7".encodeToByteArray()

    @Test
    fun `keeps the name given by the system`() {
        assertEquals("report.pdf", pickedPdf("report.pdf", bytes, DEFAULT_NAME).fileName)
    }

    @Test
    fun `uses the default name when the system gives none`() {
        assertEquals(DEFAULT_NAME, pickedPdf(null, bytes, DEFAULT_NAME).fileName)
        assertEquals(DEFAULT_NAME, pickedPdf("", bytes, DEFAULT_NAME).fileName)
        assertEquals(DEFAULT_NAME, pickedPdf("   ", bytes, DEFAULT_NAME).fileName)
    }

    private companion object {
        const val DEFAULT_NAME = "Untitled.pdf"
    }
}
