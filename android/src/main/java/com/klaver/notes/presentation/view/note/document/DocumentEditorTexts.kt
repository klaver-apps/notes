package com.klaver.notes.presentation.view.note.document

import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PageTextOrigin
import com.klaver.notes.shared.model.readableLines
import com.klaver.notes.utils.findAllOccurrences
import java.util.Locale

/*
 * What the editor of a document says of its pages (sous-étape 09, design M5, M9, M10): their
 * numbers (the pages of a PDF count each), the text read from them, and their state. Pure: tested
 * without a screen (DocumentEditorTest).
 */

/** What the phone is doing on a page, shown under it (design M10 B). Filled by 10 and 12. */
enum class PageWork {
    /** The photo is being processed (sous-étape 10): "3 · processing…". */
    PROCESSING,
    /** Its text is being read (sous-étape 12): "2 · reading the text". */
    READING,
}

/** What the line under a page says (design M10 B), `null` for nothing. */
enum class PageStatus {
    PROCESSING,
    READING,
    /** Its text was read from another image of the page (worked again on the computer, D25). */
    TEXT_TO_READ_AGAIN,
}

/**
 * The line under [page]: what the phone is doing on it, else whether its text is to read again. A
 * page never read yet says nothing: the reading of 12 says when it starts.
 */
fun pageStatus(page: NotePage, work: PageWork?): PageStatus? =
    when (work) {
        PageWork.PROCESSING -> PageStatus.PROCESSING
        PageWork.READING -> PageStatus.READING
        // Read from another image of the page; not a PDF whose pages without text are left to the
        // OCR (`partial`, D36): its text is that of the PDF as it is
        null ->
            page.text
                ?.takeIf { page.fingerprint.isNotEmpty() && it.source != page.fingerprint }
                ?.let { PageStatus.TEXT_TO_READ_AGAIN }
    }

/** The number of the first page of each entry, from 1: the pages of a PDF count each. */
fun List<NotePage>.firstPageNumbers(): List<Int> {
    var next = 1
    return map { page ->
        val first = next
        next += page.pageCount.coerceAtLeast(1)
        first
    }
}

/**
 * The search of the bar of the editor in the text read from the pages (A2 of sous-étape 21b, Q3):
 * [query], and the occurrence selected among those of all the pages, in their order ([selected]:
 * `null` when the one selected is in the text of the document).
 */
data class PageTextSearch(val query: String, val selected: Int? = null)

/**
 * The occurrences of [query] in the text of each page (start, end), ignoring the case, as the
 * search in the text of a note: those of all the pages, in their order, follow those of the text.
 */
fun List<PageText>.occurrencesOf(query: String): List<List<Pair<Int, Int>>> = map {
    it.text.findAllOccurrences(query)
}

/**
 * The text read from a page of the document, with its number: [text] whole, as read (the search,
 * the copy of "Show all"), and its [readable] lines, [hidden] lines left out ([readableLines]).
 */
data class PageText(
    val number: Int,
    val text: String,
    val origin: PageTextOrigin,
    val readable: String = text,
    val hidden: Int = 0,
) {
    /** What the panels show: the readable lines, or every line when [showAll]. */
    fun shown(showAll: Boolean): String = if (showAll) text else readable
}

/**
 * Whether [query] is in lines [read] hides: the search of the bar found it there, the panels show
 * every line for it to be seen (its results count the whole text).
 */
fun List<PageText>.queryInHiddenLines(query: String): Boolean =
    query.isNotEmpty() &&
        any { it.text.findAllOccurrences(query).size > it.readable.findAllOccurrences(query).size }

/**
 * The texts read from the pages ([texts]: the files of the texts by their names), in the order of
 * the document, the pages without text left out.
 */
fun List<NotePage>.recognizedTexts(texts: Map<String, PageTextFile>): List<PageText> {
    val numbers = firstPageNumbers()
    return flatMapIndexed { index, page ->
        val file = page.text?.file?.let(texts::get) ?: return@flatMapIndexed emptyList()
        val count = if (page.kind == NotePageKind.PDF) page.pageCount.coerceAtLeast(1) else 1
        file.pages.take(count).mapIndexedNotNull { offset, content ->
            if (content.text.isBlank()) return@mapIndexedNotNull null
            val lines = content.readableLines()
            PageText(
                numbers[index] + offset,
                lines.all,
                content.origin,
                lines.readable,
                lines.hidden,
            )
        }
    }
}

/**
 * The languages a text was read in (`fra+eng`, the codes of Tesseract), as their names in [locale]:
 * "French, English". A code the phone doesn't know is shown as it is.
 */
fun languageNames(languages: String, locale: Locale = Locale.getDefault()): List<String> =
    languages
        .split('+', ',', ' ')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .map { code ->
            val language =
                Locale.getISOLanguages().firstOrNull { iso ->
                    iso == code ||
                        runCatching { Locale.forLanguageTag(iso).isO3Language }.getOrNull() == code
                }
            language
                ?.let { Locale.forLanguageTag(it).getDisplayLanguage(locale) }
                ?.takeIf { it.isNotEmpty() }
                ?.replaceFirstChar { it.titlecase(locale) } ?: code
        }

/** The languages of all the texts read from [pages], as [languageNames]. */
fun List<NotePage>.recognizedLanguages(
    texts: Map<String, PageTextFile>,
    locale: Locale = Locale.getDefault(),
): List<String> = mapNotNull { page ->
    page.text?.file?.let(texts::get)
}
    .filter { file -> file.pages.any { it.text.isNotBlank() && it.origin == PageTextOrigin.OCR } }
    .flatMap { languageNames(it.languages, locale) }
    .distinct()
