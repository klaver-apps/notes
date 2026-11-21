package com.klaver.notes.shared.model

import com.klaver.notes.shared.sync.AttachmentKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The text of the pages of a document in the exports of both apps (D29), its JSON imported back,
 * and the pages compared by the check for duplicates.
 */
class DocumentTextTest {

    private fun image(number: Int, text: String? = "text$number.json") =
        NotePage(
            id = "page$number".padEnd(32, '0'),
            original = NoteFile("original$number.jpg", "IMG_$number.jpg", "image/jpeg"),
            processed = "processed$number.jpg",
            text = text?.let { PageTextRef(it, "processed$number.jpg") },
        )

    private val pdf =
        NotePage(
            id = "pdf".padEnd(32, '0'),
            kind = NotePageKind.PDF,
            original = NoteFile("contract.pdf", "contrat.pdf", "application/pdf"),
            pageCount = 3,
            text = PageTextRef("contract.json", "contract.pdf", partial = true),
        )

    private fun file(vararg texts: String) =
        PageTextFile(pages = texts.map { PageTextContent(text = it) })

    private val files =
        mapOf(
            "text1.json" to file("Facture EDF\nMars 2026"),
            // Its second page has no text yet, its third is not in the file at all
            "contract.json" to file("Article 1", ""),
        )

    @Test
    fun theTextsAreGivenPageAfterPageAPdfForEachOfItsPages() {
        val pages = listOf(image(1), pdf, image(2), image(3, text = null))
        // text2.json is not on this device (not received yet)
        assertEquals(
            listOf("Facture EDF\nMars 2026", "Article 1", "", "", "", ""),
            pages.textsByPage(files::get),
        )
        assertEquals(emptyList(), emptyList<NotePage>().textsByPage(files::get))
    }

    private val texts = listOf("Facture EDF\nMars 2026", "", "  Article 1 ")

    @Test
    fun theExportsAddThePagesThatHaveATextWithTheirNumbers() {
        assertEquals(
            "Mes notes\n\n--- Page 1 ---\nFacture EDF\nMars 2026\n\n--- Page 3 ---\nArticle 1",
            DocumentExportText.txt("Mes notes\n", texts),
        )
        // Without a text of its own, the document begins with its pages
        assertEquals(
            "--- Page 3 ---\nArticle 1",
            DocumentExportText.txt("", listOf("", "", "Article 1")),
        )
        // Without a text read, the text of the document as a note
        assertEquals("Mes notes\n", DocumentExportText.txt("Mes notes\n", listOf("", " ")))

        assertEquals(
            "**Mes** notes\n\n## Page 1\n\nFacture EDF\nMars 2026\n\n## Page 3\n\nArticle 1",
            DocumentExportText.markdown("**Mes** notes", texts),
        )
        assertEquals(
            "<h3>Page 1</h3><p>Facture EDF<br>\nMars 2026</p><h3>Page 3</h3><p>Article 1</p>",
            DocumentExportText.html(texts) { it },
        )
        assertEquals(
            "<h3>Page 1</h3><p>a &lt;b&gt;</p>",
            DocumentExportText.html(listOf("a <b>")) {
                it.replace("<", "&lt;").replace(">", "&gt;")
            },
        )
    }

    @Test
    fun aDocumentImportedFromItsJsonIsANoteThatKeepsAllItsText() {
        assertEquals(
            NoteType.NOTE to
                "Mes notes\n\n--- Page 1 ---\nFacture EDF\nMars 2026\n\n--- Page 3 ---\nArticle 1",
            importedFromJson(NoteType.DOCUMENT, "Mes notes", texts),
        )
        assertEquals(NoteType.NOTE to "", importedFromJson(NoteType.DOCUMENT, "", emptyList()))
        // The other types are left as they are
        assertEquals(NoteType.NOTE to "Texte", importedFromJson(NoteType.NOTE, "Texte", texts))
        assertEquals(NoteType.LIST to "", importedFromJson(NoteType.LIST, "", texts))
    }

    /** Files by name: their content, as the folder of a device holds them. */
    private val contents =
        mapOf(
            "original1.jpg" to "photo 1",
            "processed1.jpg" to "page 1",
            "copy-original1.jpg" to "photo 1",
            "copy-processed1.jpg" to "page 1",
            "other-processed1.jpg" to "page 1 again",
            "text1.json" to "",
            "copy-text1.json" to "",
        )

    private fun size(kind: AttachmentKind, name: String) = contents[name]?.length?.toLong() ?: -1L

    private fun sameFile(kind: AttachmentKind, a: String, b: String): Boolean {
        val one = contents[a] ?: return false
        return one == contents[b]
    }

    /** The texts of the pages: by the name of their file. */
    private val textFiles =
        mapOf(
            "text1.json" to file("Facture"),
            "copy-text1.json" to file("Facture"),
            "other-text1.json" to file("Facturé"),
        )

    private fun texts(pages: List<NotePage>) = pages.textsByPage(textFiles::get)

    /** [image] 1 as a restore gives it back: other names, other identity, the same contents. */
    private fun restored(
        processed: String = "copy-processed1.jpg",
        text: String = "copy-text1.json",
    ) =
        image(1)
            .copy(
                id = "restored".padEnd(32, '0'),
                original = image(1).original!!.copy(localName = "copy-original1.jpg"),
                processed = processed,
                text = PageTextRef(text, processed),
            )

    private fun duplicates(a: List<NotePage>, b: List<NotePage>) =
        PageDuplicates.key(a, ::size) == PageDuplicates.key(b, ::size) &&
            PageDuplicates.sameFiles(a, b, ::sameFile, ::texts)

    @Test
    fun twoDocumentsWithTheSamePagesAreDuplicatesWhateverTheNamesOfTheirFiles() {
        assertTrue(duplicates(listOf(image(1)), listOf(restored())))
        assertTrue(duplicates(emptyList(), emptyList()))
    }

    @Test
    fun anythingOfThePagesThatDiffersMakesThemDifferent() {
        val page = listOf(image(1))
        // Another page as the processed file (the same size: told by the content)
        assertFalse(duplicates(page, listOf(restored(processed = "other-processed1.jpg"))))
        // Another text read
        assertFalse(duplicates(page, listOf(restored(text = "other-text1.json"))))
        // Its text to read again on one side only
        assertFalse(
            duplicates(page, listOf(restored().let { it.copy(text = it.text!!.copy(source = "")) }))
        )
        // Other settings, another place, a page more
        assertFalse(
            duplicates(page, listOf(restored().copy(settings = PageSettings(rotation = 180))))
        )
        assertFalse(duplicates(page + image(2), listOf(image(2), image(1))))
        assertFalse(duplicates(page, page + image(2)))
        // When in doubt (a file missing), not a duplicate
        assertFalse(
            duplicates(
                page,
                listOf(
                    restored().copy(original = image(1).original!!.copy(localName = "gone.jpg"))
                ),
            )
        )
    }
}
