package com.klaver.notes.shared.model

import com.klaver.notes.shared.sync.AttachmentKind
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * An entry of the pages of a document ([Note.pages], a note of type [NoteType.DOCUMENT]), the same
 * class on both apps: an image page (a photo scanned or an image imported), or a whole imported PDF
 * ([NotePageKind.PDF]), which is one entry of [pageCount] pages: it moves as one block and nothing
 * comes between its pages. The number of pages of a document is [pageCount] of the note, never the
 * size of the list.
 *
 * Everything heavy is a file, an attachment of the note like the others, written once under a
 * random name and never changed: working a page again writes a new [processed] file.
 *
 * @property id the identity of the entry, given once ([newPageId] form: 32 hexadecimal characters),
 *   never changed: what the merge and the functions below name it by
 * @property original the photo as the camera gave it or the image as it was imported (images), or
 *   the PDF as it was imported, byte for byte (files)
 * @property processed an image page only: the file of the page as it is shown and exported, every
 *   setting applied, rotation included (images); `null` while it is not made yet, or for an image
 *   kept as it is ([original] is shown then)
 * @property settings an image page only: what made [processed] from [original]
 * @property pageCount the number of pages of the PDF; 1 for an image page
 * @property text the text read from the entry, `null` if none was read yet
 */
@Serializable
data class NotePage(
    val id: String,
    val kind: NotePageKind = NotePageKind.IMAGE,
    val original: NoteFile? = null,
    val processed: String? = null,
    val settings: PageSettings? = null,
    val pageCount: Int = 1,
    val text: PageTextRef? = null,
) {
    /**
     * What tells whether the entry changed since its text was read: the name of the file the text
     * is read from ([processed], else [original]). A file never changes, so the name changes if and
     * only if the image does. Empty for an entry without any file.
     */
    val fingerprint: String
        get() = (if (kind == NotePageKind.IMAGE) processed else null) ?: original?.localName ?: ""

    /**
     * "OCR to do again": no text was read, or it was read from another image than the one shown
     * (the page was worked again), or pages of the PDF have none yet. Computed, never stored: it
     * can't disagree with the image.
     */
    val needsText: Boolean
        get() =
            fingerprint.isNotEmpty() && (text == null || text.source != fingerprint || text.partial)

    /** The files this entry names: kind and name. */
    fun attachmentKeys(): List<Pair<AttachmentKind, String>> {
        val keys = ArrayList<Pair<AttachmentKind, String>>(3)
        val originalKind =
            if (kind == NotePageKind.PDF) AttachmentKind.FILE else AttachmentKind.IMAGE
        original?.let { keys += originalKind to it.localName }
        processed?.let { keys += AttachmentKind.IMAGE to it }
        text?.file?.takeIf { it.isNotEmpty() }?.let { keys += AttachmentKind.FILE to it }
        return keys
    }
}

@Serializable
enum class NotePageKind {
    IMAGE,
    PDF,
}

/**
 * What made the processed file of an image page from its original (taken from the page metadata of
 * FairScan), kept to take the crop up where it was.
 *
 * @property quad the frame of the page on the original, before rotation, each point from 0 to 1;
 *   `null`: the whole image
 * @property rotation degrees clockwise, 0, 90, 180 or 270: the orientation of the shot plus the
 *   rotations of the user
 * @property colorMode the choice of the user, `null`: automatic
 * @property autoColorMode what the automatic choice gave when the page was taken
 * @property sourceWidth pixels of the original
 * @property focalLength millimetres; with [sensorWidth] and [subjectDistance] (millimetres), the
 *   physical size of the page in the PDF
 */
@Serializable
data class PageSettings(
    val quad: PageQuad? = null,
    val rotation: Int = 0,
    val colorMode: PageColorMode? = null,
    val autoColorMode: PageColorMode? = null,
    val sourceWidth: Int? = null,
    val sourceHeight: Int? = null,
    val focalLength: Float? = null,
    val sensorWidth: Float? = null,
    val subjectDistance: Float? = null,
)

@Serializable
data class PageQuad(
    val topLeft: PagePoint,
    val topRight: PagePoint,
    val bottomRight: PagePoint,
    val bottomLeft: PagePoint,
)

@Serializable data class PagePoint(val x: Double, val y: Double)

@Serializable
enum class PageColorMode {
    COLOR,
    GRAYSCALE,
    BLACK_AND_WHITE,
}

/**
 * The text read from an entry, kept in a file of its own ([PageTextFile], among the files): the
 * note stays light whatever the size of the document.
 *
 * @property file the name of the file of the text
 * @property source the [NotePage.fingerprint] the text was read from; empty: to read again
 * @property partial pages of the PDF have no text yet (to be read by the phone)
 */
@Serializable
data class PageTextRef(val file: String, val source: String = "", val partial: Boolean = false)

/**
 * The content of the file of the text of an entry (JSON, [PageTextFile.encode]): what the OCR of
 * the phone read, or the text taken from an imported PDF. Never changed once written.
 *
 * @property source the [NotePage.fingerprint] it was read from
 * @property engine what read it ("tesseract", "pdf"...)
 * @property languages the languages of the recognition ("fra+eng"), empty if none
 * @property timestamp when it was read, milliseconds
 * @property pages one for an image page, one per page for a PDF
 */
@Serializable
data class PageTextFile(
    val version: Int = VERSION,
    val source: String = "",
    val engine: String = "",
    val languages: String = "",
    val timestamp: Long = 0,
    val pages: List<PageTextContent> = emptyList(),
) {
    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        const val VERSION = 1

        /** The extension of the name of the file of a text. */
        const val EXTENSION = "json"

        private val json =
            kotlinx.serialization.json.Json {
                ignoreUnknownKeys = true
                encodeDefaults = false
                explicitNulls = false
                coerceInputValues = true
            }

        /** `null` if [text] is not the file of a text. */
        fun decode(text: String): PageTextFile? =
            try {
                json.decodeFromString(serializer(), text)
            } catch (_: IllegalArgumentException) {
                null
            }
    }
}

/**
 * The text of one page.
 *
 * @property text plain text, for the search, the copy and the exports
 * @property origin where it comes from; [PageTextOrigin.NONE]: not read yet
 * @property width pixels of the image the words were read on ([words] are placed on it)
 * @property words each word at its place, for the text layer of the PDF; empty for the text of a
 *   PDF
 */
@Serializable
data class PageTextContent(
    val text: String = "",
    val origin: PageTextOrigin = PageTextOrigin.OCR,
    val width: Int = 0,
    val height: Int = 0,
    val words: List<PageWord> = emptyList(),
)

@Serializable
enum class PageTextOrigin {
    OCR,
    PDF,
    NONE,
}

/**
 * A word and its box on the image, in pixels from the top left (the `OcrTextBox` of FairScan).
 *
 * @property lineHeight the height of its line
 * @property lineBottom the bottom of its line
 */
@Serializable
data class PageWord(
    @SerialName("t") val text: String,
    @SerialName("l") val left: Int,
    @SerialName("u") val top: Int,
    @SerialName("r") val right: Int,
    @SerialName("b") val bottom: Int,
    @SerialName("h") val lineHeight: Int = 0,
    @SerialName("e") val lineBottom: Int = 0,
)

/** What became of a text written for a page ([withText]). */
enum class PageTextWrite {
    WRITTEN,
    /**
     * The page is not the one the text was read from any more, or is gone: the text is thrown away.
     */
    CHANGED,
    /** An editor holds the note: to try again once it gave it back. */
    HELD,
    /** No such document any more. */
    MISSING,
}

/** The number of pages of this document: the pages of a PDF count each. */
val Note.pageCount: Int
    get() = pages.sumOf { it.pageCount.coerceAtLeast(1) }

/** Whether this document holds an imported PDF. */
val Note.hasPdf: Boolean
    get() = pages.any { it.kind == NotePageKind.PDF }

/** The files the pages name: kind and name. */
fun List<NotePage>.attachmentKeys(): List<Pair<AttachmentKind, String>> = flatMap {
    it.attachmentKeys()
}

/**
 * The files this note names, those of its pages included: kind and name. The one place that tells
 * it: a file left out of it is taken for a file without note, and deleted.
 */
fun Note.attachmentKeys(): List<Pair<AttachmentKind, String>> =
    images.map { AttachmentKind.IMAGE to it.localName } +
        files.map { AttachmentKind.FILE to it.localName } +
        audios.map { AttachmentKind.AUDIO to it.name } +
        pages.attachmentKeys()

/** The names of the files of the texts of these pages. */
fun List<NotePage>.textFiles(): List<String> = mapNotNull { page ->
    page.text?.file?.takeIf { it.isNotEmpty() }
}

/** These pages with [added] put at [index] (at the end by default); an id already there is left. */
fun List<NotePage>.withPagesAdded(added: List<NotePage>, index: Int = size): List<NotePage> {
    val known = mapTo(HashSet()) { it.id }
    val new = added.filter { known.add(it.id) }
    if (new.isEmpty()) return this
    val at = index.coerceIn(0, size)
    return take(at) + new + drop(at)
}

fun List<NotePage>.withPagesRemoved(ids: Collection<String>): List<NotePage> {
    if (none { it.id in ids }) return this
    return filter { it.id !in ids }
}

/** These pages with the entry [id] moved to [index] (its place once it is taken out). */
fun List<NotePage>.withPageMoved(id: String, index: Int): List<NotePage> {
    val page = firstOrNull { it.id == id } ?: return this
    val others = filter { it.id != id }
    val at = index.coerceIn(0, others.size)
    val moved = others.take(at) + page + others.drop(at)
    return if (moved == this) this else moved
}

/**
 * These pages with the page [index] (from 0) of the imported PDF [from] taken out (P9 of 21c of
 * `archive/document-scanning`): the entry keeps its identity and its place, and names [pdf] now,
 * the PDF written again without that page (a file is never changed), of one page less, with [text]
 * as its text ([PageTextFile.withoutPage], read from [pdf]). The only page of a PDF takes the entry
 * with it. `null` when the entry is not [from] any more (changed meanwhile: a page taken out, a
 * text written, removed): nothing is written, the caller starts again from the entry as it is now.
 */
fun List<NotePage>.withPdfPageRemoved(
    from: NotePage,
    index: Int,
    pdf: String?,
    text: PageTextRef?,
): List<NotePage>? {
    val page = firstOrNull { it.id == from.id } ?: return null
    if (page != from || page.kind != NotePageKind.PDF) return null
    if (index !in 0 until page.pageCount.coerceAtLeast(1)) return null
    if (page.pageCount <= 1) return withPagesRemoved(listOf(page.id))
    val original = page.original ?: return null
    if (pdf == null) return null
    val shown = page.copy(original = original.copy(localName = pdf), pageCount = page.pageCount - 1)
    return map { if (it === page) shown.copy(text = text) else it }
}

/**
 * This text of a PDF without the text of its page [index] (from 0): the text of the PDF written
 * again without that page ([withPdfPageRemoved]); the others stay as they were read, in order.
 */
fun PageTextFile.withoutPage(index: Int): PageTextFile =
    copy(pages = pages.filterIndexed { at, _ -> at != index })

/**
 * Whether pages of this text have none yet: left to the OCR of the phone (`PageTextRef.partial`).
 */
val PageTextFile.isPartial: Boolean
    get() = pages.any { it.origin == PageTextOrigin.NONE }

/**
 * These pages with the processed file and the settings of the image page [id] replaced; `null` if
 * there is no such image page. Its text stays (still searched) and is to read again.
 */
fun List<NotePage>.withProcessed(
    id: String,
    processed: String?,
    settings: PageSettings?,
): List<NotePage>? {
    val page = firstOrNull { it.id == id && it.kind == NotePageKind.IMAGE } ?: return null
    return map { if (it === page) it.copy(processed = processed, settings = settings) else it }
}

/**
 * These pages with [text] as the text of the entry [id], read from the fingerprint [source]: `null`
 * if the entry is gone or is not the one the text was read from any more ([NotePage.fingerprint]
 * changed since: the result of the OCR is thrown away, the page stays to read again).
 */
fun List<NotePage>.withText(id: String, source: String, text: PageTextRef): List<NotePage>? {
    val page = firstOrNull { it.id == id } ?: return null
    if (source.isEmpty() || page.fingerprint != source) return null
    return map { if (it === page) it.copy(text = text.copy(source = source)) else it }
}

/**
 * These pages with the text of the entry [id] marked to read again ([stale]), or said to be the
 * text of the page as it is; `null` if there is no such entry or if it has no text.
 */
fun List<NotePage>.withTextStale(id: String, stale: Boolean): List<NotePage>? {
    val page = firstOrNull { it.id == id } ?: return null
    val text = page.text ?: return null
    val source = if (stale) "" else page.fingerprint
    return map { if (it === page) it.copy(text = text.copy(source = source)) else it }
}

/**
 * These pages with each of their files named as [rename] says (kind and name of the file; `null`:
 * the file is lost), for a note put back from a backup: its files are restored under their names,
 * or under new ones when the note is restored as another note.
 * - Files that keep their names leave the pages as they are, to the letter: a note restored under
 *   its identity is the note the other devices have.
 * - A text stays the text of its page: read from the file shown ([NotePage.fingerprint]), its
 *   source follows the new name of that file; to read again, it stays so.
 * - An entry keeps what is left of its files: without its photo, the page made from it is still
 *   shown; without the page made, the photo is shown (its text is then to read again); without the
 *   file of its text, it has no text. An entry left without anything to show (both images lost, the
 *   PDF lost) goes, and the file of its text is not asked for.
 * - A file that several entries name (two pages made from one photo) is asked for once, and has one
 *   name for all of them.
 */
fun List<NotePage>.withFilesRenamed(
    rename: (kind: AttachmentKind, name: String) -> String?
): List<NotePage> {
    val names = HashMap<Pair<AttachmentKind, String>, String?>()
    return mapNotNull { page ->
        page.withFilesRenamed { kind, name ->
            val key = kind to name
            if (key in names) names[key] else rename(kind, name).also { names[key] = it }
        }
    }
}

private fun NotePage.withFilesRenamed(rename: (AttachmentKind, String) -> String?): NotePage? {
    val page = this
    val before = page.fingerprint
    val originalKind =
        if (page.kind == NotePageKind.PDF) AttachmentKind.FILE else AttachmentKind.IMAGE
    val original =
        page.original?.let { file ->
            rename(originalKind, file.localName)?.let { name ->
                if (name == file.localName) file else file.copy(localName = name)
            }
        }
    val processed = page.processed?.let { rename(AttachmentKind.IMAGE, it) }
    val renamed = page.copy(original = original, processed = processed)
    val shown = renamed.fingerprint
    if (before.isNotEmpty() && shown.isEmpty()) return null
    val text = page.text ?: return renamed
    val file = if (text.file.isEmpty()) "" else rename(AttachmentKind.FILE, text.file)
    if (file == null) return renamed.copy(text = null)
    // The name now of the file that was shown, `null` if it is lost (another one is shown)
    val followed =
        if (page.kind == NotePageKind.IMAGE && page.processed != null) processed
        else original?.localName
    val source =
        when {
            // Read from the file shown: its source follows the name of that file
            text.source == before -> followed ?: text.source
            // Read from an older file: never taken for the text of the file shown now
            text.source == shown -> ""
            else -> text.source
        }
    return renamed.copy(text = text.copy(file = file, source = source))
}

/** Whether this can be the identity of a page: a short plain text, never empty. */
fun String.isPageId(): Boolean =
    length in 16..64 && all { it in '0'..'9' || it in 'a'..'z' || it in 'A'..'Z' || it == '-' }
