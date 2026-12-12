package com.klaver.notes.desktop.main

import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.PageTextContent
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PageWord

/**
 * Documents whose pages hold the garbage the OCR of the phone writes for handwriting or a photo, as
 * Tesseract really wrote it on the Pixel 7 (its text and the words it was sure of): for the cards
 * and the panels of the recognized text, which show the readable lines only. Written over the
 * sample notes, their pages are those of the sample documents (their images already read by
 * [MainTestData.thumbnails]).
 */
internal object GarbageDocuments {
    /** Lines Tesseract wrote for handwriting, not one readable. */
    const val HANDWRITING =
        "EDF ‘—~ ﬁ|| ;Ê_ ee ee a — ——_ Sa\n| | | | j\nat Lidox jee | Ces (c) ~ — =\n" +
            "+ | | = La De | | | | + + + + +"

    /** The words of [HANDWRITING] Tesseract was sure of (a confidence above 50). */
    const val HANDWRITING_SURE =
        "EDF ‘—~ ﬁ|| ;Ê_ ee ee a — ——_ Sa | | | | at Lidox Ces (c) + | | = | | | | + + + + +"

    /** A page of an invoice, a line of garbage among its lines (Tesseract sure of it all). */
    const val INVOICE =
        "Facture n° 2026-118\nEDF ‘—~ ﬁ|| ;Ê_ ee ee a — ——_ Sa\nMontant TTC : 128,40 €"

    const val INVOICE_READABLE = "Facture n° 2026-118\nMontant TTC : 128,40 €"

    /** 28 November 2025, a year before the sample notes: its date is written with its year. */
    const val LAST_YEAR = 1_764_324_000_000L

    private const val DAY = 24 * 60 * 60 * 1000L

    /** What Tesseract read: [text], sure of the words [sure] of it, in their order. */
    fun tesseract(text: String, sure: String = text) =
        PageTextContent(
            text = text,
            words =
                sure.split(' ', '\n').filter { it.isNotEmpty() }.map { PageWord(it, 0, 0, 1, 1) },
        )

    /** A page scanned, the first page of the lease. */
    fun scan(number: Int) =
        NotePage(
            id = "9a7b1e0000000000000000009a%06x".format(number),
            original = NoteFile(SampleData.PAGE_LEASE_1, "IMG_$number.jpg", "image/jpeg"),
            processed = SampleData.PAGE_LEASE_1_DONE,
        )

    /** The PDF of the insurance imported again under the name [name] ("": none). */
    fun pdf(number: Int, name: String) =
        NotePage(
            id = "9a7b1e0000000000000000009b%06x".format(number),
            kind = NotePageKind.PDF,
            original = NoteFile(SampleData.PDF_INSURANCE, name, "application/pdf"),
            pageCount = SampleData.INSURANCE_TEXTS.size,
        )

    /** A document of [pages] created at [created], the text read from each page in [texts]. */
    fun document(
        storage: NotesStorage,
        title: String,
        pages: List<NotePage>,
        texts: Map<NotePage, List<PageTextContent>>,
        created: Long,
    ): String {
        val note =
            Note(
                type = NoteType.DOCUMENT,
                title = title,
                pages = pages,
                timestamp = created,
                modifiedTimestamp = created,
            )
        val id = storage.database.writeBlocking { createNote(note).id }
        for ((page, contents) in texts) {
            storage.documents.writeText(
                id,
                page.id,
                page.fingerprint,
                PageTextFile(engine = "tesseract", languages = "fra", pages = contents),
            )
        }
        return id
    }

    /** The ids of the documents [fill] writes. */
    class Ids(
        val titled: String,
        val scanned: String,
        val named: String,
        val unnamed: String,
        val invoice: String,
    )

    /**
     * Writes five documents created before [now]: one titled and a scan without title, of
     * handwriting; two PDFs of garbage without title, one with a name; a scanned invoice without
     * title, a line of garbage among its lines.
     */
    fun fill(storage: NotesStorage, now: Long = SampleData.NOW): Ids {
        val handwriting = tesseract(HANDWRITING, HANDWRITING_SURE)
        val pdfPages = List(SampleData.INSURANCE_TEXTS.size) { handwriting }
        val titled = scan(1)
        val scanned = scan(2)
        val named = pdf(3, "releve-compteur.pdf")
        val unnamed = pdf(4, "")
        val invoice = scan(5)
        return Ids(
            titled =
                document(
                    storage,
                    "Cours de physique",
                    listOf(titled),
                    mapOf(titled to listOf(handwriting)),
                    now - 2 * DAY,
                ),
            scanned =
                document(
                    storage,
                    "",
                    listOf(scanned),
                    mapOf(scanned to listOf(handwriting)),
                    now - 7 * DAY,
                ),
            named = document(storage, "", listOf(named), mapOf(named to pdfPages), now - 9 * DAY),
            unnamed = document(storage, "", listOf(unnamed), mapOf(unnamed to pdfPages), LAST_YEAR),
            invoice =
                document(
                    storage,
                    "",
                    listOf(invoice),
                    mapOf(invoice to listOf(tesseract(INVOICE))),
                    now - 11 * DAY,
                ),
        )
    }
}
