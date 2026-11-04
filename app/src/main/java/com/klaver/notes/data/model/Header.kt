package com.klaver.notes.data.model

/**
 * Section title of a note list. A data class: the list is rebuilt with new headers at each change
 * of the notes, they must equal the displayed ones, otherwise the RecyclerView removes and inserts
 * them again, which reshuffles the cards of the grid.
 *
 * @param iconResId small icon displayed before the label (0: none).
 */
data class Header(val label: String, val iconResId: Int = 0) : Item
