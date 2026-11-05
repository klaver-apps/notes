package com.klaver.notes.data.model

/**
 * Section title of a note list. A data class: the list is rebuilt with new headers at each change
 * of the notes, they must equal the displayed ones, otherwise the RecyclerView removes and inserts
 * them again, which reshuffles the cards of the grid.
 *
 * @param iconResId small icon displayed before the label (0: none).
 * @param section the section of the notes this header is above, which places it in a sorted list
 *   (null: a header placed by its own sort, see BaseNoteReminderPeriodSort).
 */
data class Header(
    val label: String,
    val iconResId: Int = 0,
    val section: NoteSection? = null,
) : Item

/**
 * The sections of a list of notes, in their order: the pinned notes, the other notes, then the
 * archived notes (shown with the active ones in the view of a label).
 */
enum class NoteSection {
    PINNED,
    OTHERS,
    ARCHIVED;

    companion object {
        fun of(note: BaseNote) =
            when {
                note.folder == Folder.ARCHIVED -> ARCHIVED
                note.pinned -> PINNED
                else -> OTHERS
            }
    }
}
