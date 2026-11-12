package com.klaver.notes.shared.model

/**
 * The longest text (and title) an editor keeps, in UTF-16 code units: what 1.5 MB hold in the worst
 * case, four bytes a character (`BaseNoteDao.MAX_BODY_CHAR_LENGTH` of the Android app, checked by a
 * test of the module android). A longer text typed or pasted is cut at this length.
 */
const val MAX_NOTE_TEXT_LENGTH: Int = 393_216

/**
 * Whether this note and [other] are the same note for the user: equal but for their date of
 * modification, as the editor of the Android app compares them (`BaseNote.equals`).
 */
fun Note.isSameAs(other: Note): Boolean = copy(modifiedTimestamp = other.modifiedTimestamp) == other

/**
 * The note an editor writes when it saves this note, [previous] being the note as the editor opened
 * it or last saved it; `null` when there is nothing to save. The date of modification follows the
 * rules of the editor of the Android app (`NoteModel.saveNote`), so that the devices date a note
 * the same way:
 * - a change of the note (its text, title, items, labels, colour, pinning, attachments…) dates it
 *   [now];
 * - a note only moved (archived, restored, hidden or shown again) keeps the date of [previous], but
 *   a note put in the bin, which is dated of its deletion (the start of its delay before being
 *   removed for good);
 * - a list whose tasks were only folded or unfolded keeps it too.
 */
fun Note.datedForSave(previous: Note, now: Long): Note? {
    if (isSameAs(previous)) return null
    val date =
        when {
            isOnlyMoveOf(previous) ->
                if (folder == NoteFolder.DELETED) now else previous.modifiedTimestamp
            isOnlyFoldOf(previous) -> previous.modifiedTimestamp
            else -> now
        }
    return copy(modifiedTimestamp = date)
}

/**
 * The date of modification this note, moved from [previous], has without its move ("Undo" of a move
 * made in the editor gives it back with its folder): the date of [previous] when it was only moved,
 * [now] when it was changed too. As `NoteModel.modifiedTimestampWithoutMove` of the Android app.
 */
fun Note.dateWithoutMove(previous: Note, now: Long): Long =
    if (isOnlyMoveOf(previous)) previous.modifiedTimestamp else now

/** Moved to another folder, or hidden or shown again, and nothing else. */
private fun Note.isOnlyMoveOf(previous: Note): Boolean =
    (folder != previous.folder || hidden != previous.hidden) &&
        copy(folder = previous.folder, hidden = previous.hidden).isSameAs(previous)

/** Tasks folded or unfolded, and nothing else. */
private fun Note.isOnlyFoldOf(previous: Note): Boolean {
    fun Note.unfolded() = copy(items = items.map { it.copy(collapsed = false) })
    return !isSameAs(previous) && unfolded().isSameAs(previous.unfolded())
}
