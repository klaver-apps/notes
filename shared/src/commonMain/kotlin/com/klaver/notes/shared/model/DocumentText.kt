package com.klaver.notes.shared.model

/**
 * The text read from each page of these pages, page after page: one text per page of the document
 * (a PDF of 12 pages gives 12, in its order), so that the n-th text is the text of the page n + 1.
 * Empty for a page whose text is not here (not read yet, its file not received yet, or a page
 * without any text). Read from the files of the texts themselves ([read]: the file of the text of
 * that name, `null` if it is missing), never from the index of the search, which can lack a row.
 */
fun List<NotePage>.textsByPage(read: (String) -> PageTextFile?): List<String> = flatMap { page ->
    val count = page.pageCount.coerceAtLeast(1)
    val file = page.text?.file?.takeIf { it.isNotEmpty() }?.let(read)
    List(count) { index -> file?.pages?.getOrNull(index)?.text.orEmpty() }
}

/**
 * The text of the pages of a document in the exports of the notes (D29), the same on both apps: a
 * file exported by one app reads as one exported by the other. After the text of the document, each
 * page that has a text gets a section of its own, titled with its number ([pageTitle]); the pages
 * without text are left out, their numbers stay those of the document.
 *
 * The PDF of the document goes beside the exported file (Android `exportDocumentPdfBeside`, Linux
 * app `NoteExport.exportToFolder`): sous-étapes 15 and 18.
 */
object DocumentExportText {
    /**
     * The title of the section of the page [number] (1 for the first one). Not translated, as the
     * other marks of the exports ("Attached Images", "(in progress)"): the file is the same
     * whatever the language of the app that wrote it.
     */
    fun pageTitle(number: Int): String = "Page $number"

    /** The pages of [texts] (from [textsByPage]) that have a text: their number and their text. */
    fun pages(texts: List<String>): List<Pair<Int, String>> =
        texts.mapIndexedNotNull { index, text ->
            text.trim().takeIf { it.isNotEmpty() }?.let { index + 1 to it }
        }

    /** The text alone (TXT): [body], then each page as "--- Page 3 ---" and its text. */
    fun txt(body: String, texts: List<String>): String {
        val sections = pages(texts).map { (number, text) -> "--- ${pageTitle(number)} ---\n$text" }
        return join(body, sections)
    }

    /** Markdown: [markdown] (the text of the document), then each page as "## Page 3". */
    fun markdown(markdown: String, texts: List<String>): String {
        val sections = pages(texts).map { (number, text) -> "## ${pageTitle(number)}\n\n$text" }
        return join(markdown, sections)
    }

    /**
     * HTML: the sections of the pages alone, to put after the text of the document: each page as a
     * title and a paragraph, its lines separated by `<br>`. [escape] escapes a text for HTML.
     */
    fun html(texts: List<String>, escape: (String) -> String): String = buildString {
        for ((number, text) in pages(texts)) {
            append("<h3>${escape(pageTitle(number))}</h3>")
            // Line by line: an escape may write the end of a line as a character reference
            append("<p>${text.lines().joinToString("<br>\n") { escape(it) }}</p>")
        }
    }

    /** The property of the JSON of a document that holds [textsByPage], every page in its order. */
    const val JSON_PAGE_TEXTS = "pageTexts"

    private fun join(body: String, sections: List<String>): String =
        if (sections.isEmpty()) body
        else (listOf(body.trimEnd()).filter { it.isNotEmpty() } + sections).joinToString("\n\n")
}

/**
 * A document read from its JSON export ([DocumentExportText.JSON_PAGE_TEXTS]), imported: a JSON
 * file holds no file, so it can't give the pages back. It becomes a note of type [NoteType.NOTE]
 * whose text is the text of the document followed by the text of its pages, as its TXT export
 * ([DocumentExportText.txt]): nothing of its text is lost, and no document without its pages is
 * made. Its formatting stays where it was, at the start of the text. A note of another type is
 * returned as it is.
 */
fun importedFromJson(
    type: NoteType,
    body: String,
    pageTexts: List<String>,
): Pair<NoteType, String> =
    if (type != NoteType.DOCUMENT) type to body
    else NoteType.NOTE to DocumentExportText.txt(body, pageTexts)
