package com.klaver.notes.desktop.main

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteColor
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.storedLayout

/** The sections of a list of notes, as `NoteSection` of Notes Android. */
enum class NoteSection {
    PINNED,
    OTHERS,
    ARCHIVED;

    companion object {
        fun of(note: Note) =
            when {
                note.folder == NoteFolder.ARCHIVED -> ARCHIVED
                note.pinned -> PINNED
                else -> OTHERS
            }
    }
}

/** A line of a list of notes: the header of a section, or a note. */
sealed interface ListEntry {
    val key: String

    data class Header(val section: NoteSection) : ListEntry {
        override val key = "header-$section"
    }

    data class Card(val note: StoredNote) : ListEntry {
        override val key = note.id
    }
}

/**
 * The notes of [notes] (in the order of the database) with the headers of their sections, as
 * `createItemsFromNotes` of Notes Android: "Pinned" and "Others" when notes are pinned, "Archived"
 * above the archived notes (the view of a label shows both).
 */
fun sectioned(notes: List<StoredNote>): List<ListEntry> {
    if (notes.isEmpty()) return emptyList()
    val sections = notes.groupBy { NoteSection.of(it.note) }
    val pinned = sections[NoteSection.PINNED].orEmpty()
    val others = sections[NoteSection.OTHERS].orEmpty()
    val archived = sections[NoteSection.ARCHIVED].orEmpty()
    return buildList {
        if (pinned.isNotEmpty()) {
            add(ListEntry.Header(NoteSection.PINNED))
            pinned.forEach { add(ListEntry.Card(it)) }
            if (others.isNotEmpty()) add(ListEntry.Header(NoteSection.OTHERS))
        }
        others.forEach { add(ListEntry.Card(it)) }
        if (archived.isNotEmpty()) {
            add(ListEntry.Header(NoteSection.ARCHIVED))
            archived.forEach { add(ListEntry.Card(it)) }
        }
    }
}

/**
 * A part of a text around a searched word, as `extractSearchSnippet` of Notes Android: the whole
 * text when it is short, otherwise [SNIPPET_SIZE] characters on each side of the word, "..." where
 * the text is cut.
 *
 * @property start where the word is in [text]
 */
data class Snippet(val text: String, val start: Int, val length: Int)

fun searchSnippet(text: String, keyword: String): Snippet? {
    if (keyword.isEmpty()) return null
    val index = text.indexOf(keyword, ignoreCase = true)
    if (index < 0) return null
    if (text.length <= 2 * SNIPPET_SIZE + keyword.length) {
        return Snippet(text, index, keyword.length)
    }
    val start = (index - SNIPPET_SIZE).coerceAtLeast(0)
    val end = (index + keyword.length + SNIPPET_SIZE).coerceAtMost(text.length)
    val prefix = if (start > 0) ELLIPSIS else ""
    val suffix = if (end < text.length) ELLIPSIS else ""
    return Snippet(
        prefix + text.substring(start, end) + suffix,
        prefix.length + index - start,
        keyword.length,
    )
}

private const val SNIPPET_SIZE = 100
private const val ELLIPSIS = "..."

/** Items of a list shown around the item that has the searched word, as Notes Android. */
const val SEARCH_SNIPPET_ITEMS = 2

/**
 * The items of a list as its card shows them: in the order Notes Android keeps them with its
 * default setting (checked tasks at the bottom, `storedLayout`).
 */
fun Note.cardItems(): List<NoteItem> = items.storedLayout(checkedLast = true).map { it.item }

/**
 * The colour of a note: [default] for the colour by default, the dark variant of a predefined
 * colour in the dark theme, a darker variant of a colour of its own.
 */
fun noteColor(color: String, dark: Boolean, default: Color): Color {
    if (color == Note.COLOR_DEFAULT) return default
    val predefined = NoteColor.of(color)
    if (dark && predefined != null) return parseColor(predefined.dark) ?: default
    val light = parseColor(color) ?: return default
    return if (dark) darkVariant(light) else light
}

/** `#RRGGBB` or `#AARRGGBB`, `null` otherwise. */
fun parseColor(value: String): Color? {
    if (!value.startsWith("#")) return null
    val hex = value.substring(1).toLongOrNull(HEX) ?: return null
    return when (value.length) {
        RGB_LENGTH -> Color(hex or OPAQUE)
        ARGB_LENGTH -> Color(hex)
        else -> null
    }
}

/**
 * A colour of its own (not of the palette) for the dark theme: a dark tone of the same hue, as
 * `deriveDarkVariant` of Notes Android (which uses HCT; here HSL, close enough for a background).
 */
fun darkVariant(color: Color): Color {
    if (color.luminance() <= DARK_LUMINANCE) return color.copy(alpha = 1f)
    val r = color.red
    val g = color.green
    val b = color.blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val hue =
        when {
            delta == 0f -> 0f
            max == r -> ((g - b) / delta).mod(HUE_SECTORS)
            max == g -> (b - r) / delta + 2f
            else -> (r - g) / delta + 4f
        } * DEGREES_PER_SECTOR
    val lightness = (max + min) / 2f
    val saturation = if (delta == 0f) 0f else delta / (1f - kotlin.math.abs(2f * lightness - 1f))
    return Color.hsl(hue, saturation.coerceAtMost(DARK_SATURATION), DARK_LIGHTNESS)
}

/** Whether text on [background] must be light (the ink of the dark theme). */
fun needsLightInk(background: Color): Boolean = background.luminance() <= INK_LUMINANCE

private const val HEX = 16
private const val RGB_LENGTH = 7
private const val ARGB_LENGTH = 9
private const val OPAQUE = 0xFF000000L
private const val DARK_LUMINANCE = 0.05f
private const val DARK_LIGHTNESS = 0.24f
private const val DARK_SATURATION = 0.35f
private const val HUE_SECTORS = 6f
private const val DEGREES_PER_SECTOR = 60f
private const val INK_LUMINANCE = 0.5f
