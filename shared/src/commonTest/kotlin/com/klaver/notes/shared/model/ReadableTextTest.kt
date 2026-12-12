package com.klaver.notes.shared.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The lines of the text read by Tesseract that a person can read: the confidence of Tesseract and
 * the shape of the words. The garbage lines below are lines Tesseract really wrote on the Pixel 7
 * test phone (handwritten notes, photos of objects, a calculator, magazine covers), with the words
 * it was confident of; the good ones are lines of invoices, letters and contracts.
 */
class ReadableTextTest {

    /** What Tesseract read: [text], and the words of it it was confident of, in their order. */
    private fun ocr(text: String, confident: String = text): PageTextContent =
        PageTextContent(
            text = text,
            origin = PageTextOrigin.OCR,
            words =
                confident
                    .split(' ', '\n')
                    .filter { it.isNotEmpty() }
                    .map { PageWord(it, 0, 0, 1, 1) },
        )

    /**
     * The lines kept of a page that holds [line] (Tesseract confident of the words [confident] of
     * it) then a line Tesseract was sure of: a page with no confident word at all would be judged
     * on the shape of its lines alone.
     */
    private fun kept(line: String, confident: String): List<String> =
        ocr("$line\n$ANCHOR", "$confident $ANCHOR").readableLines().readable.lines().filter {
            it.isNotBlank() && it != ANCHOR
        }

    private fun assertReadable(line: String, confident: String = line) {
        assertEquals(listOf(line), kept(line, confident), "should be readable: $line")
    }

    private fun assertHidden(line: String, confident: String = line) {
        assertEquals(emptyList(), kept(line, confident), "should be hidden: $line")
    }

    private companion object {
        const val ANCHOR = "Quittance de loyer"
    }

    @Test
    fun theGarbageOfTheUserIsHiddenEvenWhenTesseractIsSureOfIt() {
        assertHidden("EDF ‘—~ ﬁ|| ;Ê_ ee ee a — ——_ Sa")
    }

    @Test
    fun linesOfAFrenchInvoiceAreReadable() {
        listOf(
                "Facture n° 2026-118",
                "Facture n°12",
                "Rendez-vous le 2e mardi à 10h30",
                "EDF Électricité · relevé de mars",
                "Date : 03/12/2026",
                "Montant TTC : 128,40 €",
                "Contrat de location d'un appartement. Entre les soussignés, le bailleur et le",
                "Dépôt de garantie : 1 200 euros, rendu à la sortie après l'état des lieux.",
                "Le loyer est payé le 5 de chaque mois.",
                "Il y a un an.",
                "1. Chaque classe a un constructeur (peut-être nul)",
                "Vrai/faux Bon réflexe Fiche pratique",
                "DÉCEMBRE 2026 - N°84",
                "Relevé du compteur : 48213 kWh",
                "Facture d électricité",
            )
            .forEach { assertReadable(it) }
    }

    @Test
    fun linesOfAnEnglishLetterAreReadable() {
        listOf(
                "Dear Mr Smith,",
                "Thank you for your order of December 3.",
                "Invoice #2026-118",
                "Total due: $1,240.00",
                "I am writing to confirm the appointment.",
                "Mobile phone repair tools",
            )
            .forEach { assertReadable(it) }
    }

    @Test
    fun shortLinesOfRealDocumentsAreKeptWhenTesseractIsSureOfThem() {
        val lines =
            listOf(
                "TOTAL",
                "128,40 €",
                "03/12/2026",
                "Facture n° 2026-118",
                "IBAN FR76 3000 6000 0112 3456 7890 189",
                "contact@exemple.fr",
                "https://www.exemple.fr/contact",
                "Mandragore",
            )
        lines.forEach { assertReadable(it) }
        // The same lines, Tesseract unsure of their words
        lines.forEach { assertHidden(it, confident = "") }
    }

    @Test
    fun linesOfGarbageReadOnRealPagesAreHidden() {
        // Each line with the words Tesseract was confident of (Pixel 7)
        listOf(
                "| | | | j" to "| | | |",
                "+ | | = La De | | | | + + + + +" to "+ | | = | | | | + + + + +",
                "se eae ee eae aes eae" to "se eae ee eae aes eae",
                "ss... eee ee eevee ‘ss" to "eee ee",
                "P- Die = D\\css o + sur" to "P- Die = o + sur",
                "X- Des o A: cos (s)" to "X- Des A: cos (s)",
                "at Lidox jee | Ces (c) ~ — =" to "at Lidox Ces (c)",
                "e* In log i ' x}" to "e* In log i ' x}",
                "7 8 9 ( )" to "7 8 9 ( )",
                "4 = 6 x +" to "4 6 x +",
                "001 A1eda3 auoyd ayiqo;w" to "001 auoyd",
                "S[00) x1eda1 auoud ariqon +" to "S[00) +",
                "AP 2) » Is\\o2 bE" to "» bE",
                "= SESanSESe Se:" to "=",
                "193 ,% > 3) 14" to "3) 14",
                "[ 45 cm A" to "45 cm A",
                "‘JOURN Sa ULC)" to "‘JOURN",
                "D = PAP TEE" to "",
                "| | | | Hot]" to "| | | |",
                ". : Out" to "Out",
                "vyv" to "vyv",
                "PARRRARALLELELETT TT" to "PARRRARALLELELETT TT",
                "GrôRere Fu&ganger grüRen hôflich." to "Fu&ganger hôflich.",
            )
            .forEach { (line, confident) -> assertHidden(line, confident) }
    }

    @Test
    fun aPageOfHandwritingKeepsOnlyItsReadableLines() {
        val text =
            """
            Rapport annuel, page 10
            Mot unique : Pamplemousse
            | |
            mn 95 + of - I 82.5

            Les préconditions se trouvent dans les routines
            se eae ee eae aes eae
            """
                .trimIndent()
        val confident =
            "Rapport annuel, page 10 Mot unique : Pamplemousse | | + of - 82.5 " +
                "Les préconditions se trouvent dans les routines se eae ee eae aes eae"
        val lines = ocr(text, confident).readableLines()
        assertEquals(
            "Rapport annuel, page 10\nMot unique : Pamplemousse\n\n" +
                "Les préconditions se trouvent dans les routines",
            lines.readable,
        )
        assertEquals(3, lines.hidden)
        assertEquals(text, lines.all)
        assertEquals(text, lines.shown(showAll = true))
        assertEquals(lines.readable, lines.shown(showAll = false))
    }

    @Test
    fun aWordTesseractWasUnsureOfIsTakenForGarbage() {
        // "Hippocampe" read twice, Tesseract sure of the second one only
        val lines =
            ocr("Hippocampe\nVoir Hippocampe", confident = "Voir Hippocampe").readableLines()
        assertEquals("Voir Hippocampe", lines.readable)
        assertEquals(1, lines.hidden)
    }

    @Test
    fun theConfidentWordsAreFoundOutOfTheOrderOfTheText() {
        val text = "Montant TTC : 128,40 €\nFacture n° 2026-118\n| | | j"
        val lines =
            ocr(text, confident = "Facture n° 2026-118 Montant TTC : 128,40 € | | |")
                .readableLines()
        assertEquals("Montant TTC : 128,40 €\nFacture n° 2026-118", lines.readable)
    }

    @Test
    fun otherScriptsKeepTheConfidenceWithoutTheRulesOfLatinWords() {
        val lines =
            listOf(
                "Η σύμβαση υπογράφηκε στις 3 Δεκεμβρίου.",
                "Счёт № 2026-118 от 3 декабря",
                "請求書番号 2026-118",
                "我们今天去公园散步。",
                "فاتورة رقم ١٢٣ بتاريخ ٣ ديسمبر",
            )
        lines.forEach { assertReadable(it) }
        lines.forEach { assertHidden(it, confident = "") }
        // Scripts mixed inside a word: garbage
        assertHidden("Pαris Мoscow Lоndon")
    }

    @Test
    fun aTextWithoutWordsIsJudgedOnTheShapeOfItsLines() {
        val text =
            "Contrat de location d'un appartement.\nEDF ‘—~ ﬁ|| ;Ê_ ee ee a — ——_ Sa\n" +
                "Dépôt de garantie : 1 200 euros."
        val lines = PageTextContent(text = text).readableLines()
        assertEquals(
            "Contrat de location d'un appartement.\nDépôt de garantie : 1 200 euros.",
            lines.readable,
        )
        assertEquals(1, lines.hidden)
    }

    @Test
    fun theTextOfAPdfIsNeverFiltered() {
        val text = "Article 4 Exclusions\n| | | j\nEDF ‘—~ ﬁ|| ;Ê_ ee ee a — ——_ Sa"
        val lines = PageTextContent(text = text, origin = PageTextOrigin.PDF).readableLines()
        assertEquals(text, lines.readable)
        assertEquals(0, lines.hidden)
    }

    @Test
    fun aPageOfGarbageOnlyHasNothingReadable() {
        val text = "| | | | j\n+ | | = La De | | | | + + + + +\n7 8 9 ( )"
        val lines = ocr(text).readableLines()
        assertEquals("", lines.readable)
        assertEquals(3, lines.hidden)
    }

    // --- The start shown by the card of a document ---

    private fun imagePage(id: String, text: String?) =
        NotePage(id = id, processed = "$id.jpg", text = text?.let { PageTextRef(it, "$id.jpg") })

    @Test
    fun theCardShowsTheReadableLinesOfThePagesInTheirOrder() {
        val files =
            mapOf(
                "garbage.json" to
                    PageTextFile(pages = listOf(ocr("| | | | j\n+ | | = La De | | | | + + + + +"))),
                "invoice.json" to
                    PageTextFile(
                        pages =
                            listOf(ocr("Facture n° 2026-118\n| | | | Hot]\nMontant TTC : 128,40 €"))
                    ),
                "pdf.json" to
                    PageTextFile(
                        pages =
                            listOf(
                                PageTextContent("Article 1 Objet", origin = PageTextOrigin.PDF),
                                PageTextContent("", origin = PageTextOrigin.NONE),
                            )
                    ),
            )
        val pages =
            listOf(
                imagePage("a", "garbage.json"),
                imagePage("b", null),
                imagePage("c", "invoice.json"),
                NotePage(
                    id = "d",
                    kind = NotePageKind.PDF,
                    original = NoteFile("d.pdf", "contrat.pdf"),
                    pageCount = 2,
                    text = PageTextRef("pdf.json", "d.pdf"),
                ),
            )
        assertEquals(
            "Facture n° 2026-118\nMontant TTC : 128,40 €\nArticle 1 Objet",
            pages.readableStart(files::get),
        )
        assertEquals("Facture n° 2026", pages.readableStart(files::get, length = 15))
        assertEquals("", pages.take(2).readableStart(files::get))
    }

    @Test
    fun theCardStopsReadingTheFilesOnceItHasEnough() {
        val read = mutableListOf<String>()
        val pages = (1..5).map { imagePage("p$it", "p$it.json") }
        val start =
            pages.readableStart(
                { name ->
                    read += name
                    PageTextFile(pages = listOf(ocr("Conditions générales du contrat de bail")))
                },
                length = 50,
            )
        assertEquals(50, start.length)
        assertEquals(listOf("p1.json", "p2.json"), read)
    }

    // --- What the card of a document without title nor readable text shows instead ---

    private val pdf =
        NotePage(
            id = "pdf",
            kind = NotePageKind.PDF,
            original = NoteFile("x.pdf", "Contrat assurance 2026.pdf", "application/pdf"),
            pageCount = 3,
        )

    private val scan = NotePage(id = "scan", processed = "scan.jpg")

    @Test
    fun aDocumentWithATitleShowsNothingMore() {
        assertNull(documentCardFallback("Bail", listOf(pdf), created = 7))
        assertNull(documentCardFallback("Bail", listOf(scan), created = 7))
    }

    @Test
    fun aDocumentWithoutTitleShowsTheNameOfItsFirstPdf() {
        assertEquals(
            DocumentCardFallback.FileName("Contrat assurance 2026.pdf"),
            documentCardFallback("", listOf(scan, pdf), created = 7),
        )
        assertEquals(
            DocumentCardFallback.FileName("Contrat assurance 2026.pdf"),
            documentCardFallback(
                "  ",
                listOf(pdf, pdf.copy(original = NoteFile("y.pdf", "Autre.pdf"))),
                7,
            ),
        )
    }

    @Test
    fun aDocumentWithoutTitleNorNameShowsWhenItWasScannedOrImported() {
        assertEquals(
            DocumentCardFallback.Scanned(7),
            documentCardFallback("", listOf(scan, scan.copy(id = "2")), created = 7),
        )
        val unnamed = pdf.copy(original = NoteFile("x.pdf", "", "application/pdf"))
        assertEquals(
            DocumentCardFallback.Imported(7),
            documentCardFallback("", listOf(unnamed, scan), created = 7),
        )
        assertEquals(
            DocumentCardFallback.Scanned(7),
            documentCardFallback("", listOf(scan, unnamed), created = 7),
        )
    }

    @Test
    fun aDocumentWithoutPagesHasNoFallback() {
        assertNull(documentCardFallback("", emptyList(), created = 7))
        assertTrue(documentCardFallback("", listOf(scan), 7) is DocumentCardFallback.Scanned)
    }
}
