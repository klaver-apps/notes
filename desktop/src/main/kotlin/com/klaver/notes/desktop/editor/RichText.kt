package com.klaver.notes.desktop.editor

import com.klaver.notes.shared.model.NoteSpan
import com.klaver.notes.shared.model.NoteType

/**
 * The formatting of the text of a note, as the editor works on it: one [StyleRun] per style, as the
 * editor of Notes Android keeps one span per style in its text (`StyleSpan`, `URLSpan`…). A note
 * keeps its formatting as [NoteSpan]s ([toNoteSpans], [toStyleRuns]): the runs of a same range are
 * one span with several styles, as Android saves them.
 *
 * The runs follow the text as the spans of Android do (`SPAN_EXCLUSIVE_EXCLUSIVE`, see
 * [afterEdit]): text typed at the start or at the end of a bold word is not bold, text typed inside
 * it is.
 */
enum class TextFormat {
    BOLD,
    ITALIC,
    MONOSPACE,
    STRIKETHROUGH,
    LINK,
}

/** The styles a user switches on and off (the link has its own dialog). */
val TOGGLED_FORMATS =
    listOf(TextFormat.BOLD, TextFormat.ITALIC, TextFormat.STRIKETHROUGH, TextFormat.MONOSPACE)

/** The characters [start] (included) to [end] (excluded) in [format]; [url] for a link. */
data class StyleRun(val start: Int, val end: Int, val format: TextFormat, val url: String? = null) {
    val isEmpty: Boolean
        get() = end <= start

    /** Whether it has some of the characters [from] to [to] (excluded). */
    fun overlaps(from: Int, to: Int): Boolean = start < to && end > from
}

/** The runs of these spans, in the order Android gives them to its text (`applySpans`). */
fun List<NoteSpan>.toStyleRuns(): List<StyleRun> = flatMap { span ->
    buildList {
        if (span.bold) add(StyleRun(span.start, span.end, TextFormat.BOLD))
        if (span.italic) add(StyleRun(span.start, span.end, TextFormat.ITALIC))
        if (span.link) add(StyleRun(span.start, span.end, TextFormat.LINK, span.linkData))
        if (span.monospace) add(StyleRun(span.start, span.end, TextFormat.MONOSPACE))
        if (span.strikethrough) add(StyleRun(span.start, span.end, TextFormat.STRIKETHROUGH))
    }
}

/**
 * The spans of a note for these runs: the runs of a same range put together in one span, in the
 * order of their first run (as `NoteModel.getFilteredSpans` of Android). Empty runs are left out.
 */
fun List<StyleRun>.toNoteSpans(): List<NoteSpan> {
    val spans = LinkedHashMap<Pair<Int, Int>, NoteSpan>()
    for (run in this) {
        if (run.isEmpty) continue
        val key = run.start to run.end
        val span = spans[key] ?: NoteSpan(run.start, run.end)
        spans[key] =
            when (run.format) {
                TextFormat.BOLD -> span.copy(bold = true)
                TextFormat.ITALIC -> span.copy(italic = true)
                TextFormat.MONOSPACE -> span.copy(monospace = true)
                TextFormat.STRIKETHROUGH -> span.copy(strikethrough = true)
                TextFormat.LINK -> span.copy(link = true, linkData = run.url)
            }
    }
    return spans.values.toList()
}

/** The characters [start] to [end] (excluded) of a text replaced by [inserted]. */
data class TextEdit(val start: Int, val end: Int, val inserted: String) {
    val removedLength: Int
        get() = end - start

    /** How much longer the text is after the edit. */
    val delta: Int
        get() = inserted.length - removedLength
}

/**
 * What changed between [old] and [new], the text of a field before and after one change made in it
 * (typing, pasting, cutting, deleting), [oldSelection] being the selection before the change
 * (`start` to `end`, in any order) and [newCursor] the cursor after it; `null` if the text is the
 * same.
 *
 * Typed or pasted text replaces the selection: when the text around the selection is unchanged,
 * that is the change. Otherwise (a character or a word deleted), the smallest change that explains
 * the new text, placed at the cursor when the same text could have been deleted at several places
 * ("aa" → "a").
 */
fun detectEdit(
    old: String,
    oldSelectionStart: Int,
    oldSelectionEnd: Int,
    new: String,
    newCursor: Int,
): TextEdit? {
    if (old == new) return null
    val a = minOf(oldSelectionStart, oldSelectionEnd).coerceIn(0, old.length)
    val b = maxOf(oldSelectionStart, oldSelectionEnd).coerceIn(0, old.length)
    val insertedLength = new.length - (old.length - (b - a))
    if (
        insertedLength >= 0 &&
            new.regionMatches(0, old, 0, a) &&
            new.regionMatches(a + insertedLength, old, b, old.length - b)
    ) {
        return TextEdit(a, b, new.substring(a, a + insertedLength))
    }
    val shortest = minOf(old.length, new.length)
    val prefix = old.commonPrefixWith(new).length.coerceAtMost(newCursor.coerceIn(0, shortest))
    val suffix = old.commonSuffixWith(new).length.coerceAtMost(shortest - prefix)
    return TextEdit(prefix, old.length - suffix, new.substring(prefix, new.length - suffix))
}

/**
 * These runs after [edit] of their text, as Android moves its spans (`SPAN_EXCLUSIVE_EXCLUSIVE`,
 * `SpannableStringBuilder.replace`):
 * - text **inserted** at the start or at the end of a run is not in it, text inserted inside is;
 * - text **deleted** takes its characters out of the runs, a run left empty is removed;
 * - text **replaced** (a selection typed over) is in a run that started where the selection starts
 *   or ended where it ends, as on Android: typing over the end of a bold word types in bold.
 */
fun List<StyleRun>.afterEdit(edit: TextEdit): List<StyleRun> {
    if (isEmpty()) return this
    val a = edit.start
    val b = edit.end
    val n = edit.inserted.length
    val replacing = b > a && n > 0
    fun start(s: Int): Int =
        when {
            s < a -> s
            s > b -> s + edit.delta
            n == 0 -> a
            replacing && s == a -> a
            else -> a + n
        }
    fun end(e: Int): Int =
        when {
            e < a -> e
            e > b -> e + edit.delta
            n == 0 -> a
            replacing && e == b -> a + n
            else -> a
        }
    return mapNotNull { run ->
        val moved = run.copy(start = start(run.start), end = end(run.end))
        if (moved.isEmpty) null else moved
    }
}

/**
 * These runs with the characters [start] to [end] in [format] (and the link [url]): the runs of the
 * same style that it touches are put together into one.
 */
fun List<StyleRun>.withFormat(
    start: Int,
    end: Int,
    format: TextFormat,
    url: String? = null,
): List<StyleRun> {
    if (end <= start) return this
    var from = start
    var to = end
    val kept = ArrayList<StyleRun>(size + 1)
    for (run in this) {
        val sameStyle = run.format == format && (format != TextFormat.LINK || run.url == url)
        if (sameStyle && run.start <= to && run.end >= from) {
            from = minOf(from, run.start)
            to = maxOf(to, run.end)
        } else {
            kept += run
        }
    }
    kept += StyleRun(from, to, format, url)
    return kept
}

/**
 * These runs without [format] (any style if `null`) on the characters [start] to [end], as "Clear
 * formatting" of Android (`removeSelectionFromSpans`): a run is cut around them, shortened or
 * removed.
 */
fun List<StyleRun>.withoutFormat(start: Int, end: Int, format: TextFormat? = null): List<StyleRun> {
    if (end <= start) return this
    return flatMap { run ->
        if ((format != null && run.format != format) || !run.overlaps(start, end)) {
            listOf(run)
        } else {
            listOfNotNull(
                run.copy(end = start).takeUnless { it.isEmpty },
                run.copy(start = end).takeUnless { it.isEmpty },
            )
        }
    }
}

/** Whether some of the characters [start] to [end] are in [format]. */
fun List<StyleRun>.hasFormat(start: Int, end: Int, format: TextFormat): Boolean = any {
    it.format == format && it.overlaps(start, end)
}

/**
 * The link the cursor [position] is in, or at an end of; with a selection ([end] after [position]),
 * the first link it has a part of.
 */
fun List<StyleRun>.linkAt(position: Int, end: Int = position): StyleRun? =
    if (end > position) firstOrNull { it.format == TextFormat.LINK && it.overlaps(position, end) }
    else firstOrNull { it.format == TextFormat.LINK && position in it.start..it.end }

/** These runs inside a text of [length] characters: runs beyond its end are cut or removed. */
fun List<StyleRun>.within(length: Int): List<StyleRun> = mapNotNull { run ->
    if (run.start >= length) null
    else
        run.copy(start = run.start.coerceAtLeast(0), end = run.end.coerceAtMost(length))
            .takeUnless { it.isEmpty }
}

/**
 * The word at (or just before) [cursor], as "Select word" of the "Aa" panel of Android: letters and
 * digits; `null` if there is none.
 */
fun String.wordAt(cursor: Int): IntRange? {
    val at = cursor.coerceIn(0, length)
    var end = at
    while (end < length && this[end].isLetterOrDigit()) end++
    if (end == at) {
        while (end > 0 && !this[end - 1].isLetterOrDigit()) end--
    }
    var start = minOf(at, end)
    while (start > 0 && this[start - 1].isLetterOrDigit()) start--
    return if (start < end) start until end else null
}

/**
 * The web addresses in this text (start and end), made links when they are pasted, as Android does
 * for a pasted text (`findWebUrls`): `http(s)://…`, `www.…` and `mailto:…`, without the punctuation
 * that ends a sentence.
 */
fun String.findWebUrls(): List<IntRange> =
    WEB_URL.findAll(this)
        .mapNotNull { match ->
            var end = match.range.last + 1
            while (end > match.range.first && this[end - 1] in TRAILING_PUNCTUATION) end--
            // A closing parenthesis is part of the address only if it opens one
            val text = substring(match.range.first, end)
            if (text.endsWith(')') && text.count { it == '(' } < text.count { it == ')' }) end--
            if (end > match.range.first) match.range.first until end else null
        }
        .toList()

private val WEB_URL = Regex("""(?i)\b(?:https?://|www\.|mailto:)[^\s<>"]+""")
private const val TRAILING_PUNCTUATION = ".,;:!?'\"»”’…"

/** The address a link opens: a web address without a scheme gets `https://`. */
fun browsableUrl(url: String): String =
    if (url.startsWith("www.", ignoreCase = true)) "https://$url" else url

// --- Links to a note (`note://<identity>/<NOTE|LIST>`), as the devices exchange them ---

private const val NOTE_URL_PREFIX = "note://"

/** Whether this link opens a note of the app. */
fun String.isNoteUrl(): Boolean = startsWith(NOTE_URL_PREFIX)

/** The identity of the note this link opens (on the PC, its identity on every device). */
fun String.noteLinkTarget(): String = substringAfter(NOTE_URL_PREFIX).substringBefore("/")

/** A link to the note [id] of [type], as Android makes them for another device. */
fun noteUrl(id: String, type: NoteType): String = "$NOTE_URL_PREFIX$id/${type.name}"

/**
 * Where [query] is in this text, without regard to case (as the search in a note of Android,
 * `findAllOccurrences`), at most [limit] times.
 */
fun String.occurrencesOf(query: String, limit: Int = MAX_OCCURRENCES): List<IntRange> {
    if (query.isEmpty()) return emptyList()
    val found = ArrayList<IntRange>()
    var from = 0
    while (from < length && found.size < limit) {
        val index = indexOf(query, from, ignoreCase = true)
        if (index < 0) break
        found += index until index + query.length
        from = index + query.length
    }
    return found
}

private const val MAX_OCCURRENCES = 20_000
