package com.klaver.notes.shared.model

import kotlin.test.Test
import kotlin.test.assertEquals

/** The title of a document made of a file, the same on both apps (A14 of 21b). */
class DocumentTitleTest {

    @Test
    fun theExtensionOfAnImageOrAPdfIsLeftOut() {
        assertEquals("essai13-quittance", documentTitleOf("essai13-quittance.jpg"))
        assertEquals("Contrat d'assurance", documentTitleOf("Contrat d'assurance.PDF"))
        assertEquals("scan.2026", documentTitleOf("scan.2026.jpeg"))
        assertEquals("IMG_0042", documentTitleOf(" IMG_0042.heic "))
    }

    @Test
    fun anyOtherTextStaysAsItIs() {
        assertEquals("Contrat v2.0", documentTitleOf("Contrat v2.0"))
        assertEquals("notes.txt", documentTitleOf("notes.txt"))
        assertEquals("Facture", documentTitleOf("Facture"))
        assertEquals(".pdf", documentTitleOf(".pdf"))
        assertEquals("", documentTitleOf(""))
    }
}
