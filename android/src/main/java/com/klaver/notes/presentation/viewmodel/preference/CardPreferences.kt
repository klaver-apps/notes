package com.klaver.notes.presentation.viewmodel.preference

/**
 * Date displayed on the note cards, as a combination of [NotesPreferences.showDateOnCards] and
 * [NotesPreferences.cardDateRelative]. The full date follows the format of the device.
 */
enum class CardDate {
    NONE,
    RELATIVE,
    FULL;

    companion object {
        fun of(showDate: Boolean, relative: Boolean): CardDate =
            when {
                !showDate -> NONE
                relative -> RELATIVE
                else -> FULL
            }
    }

    /** Format of the date of the cards: relative, or medium in the language of the device. */
    val dateFormat: DateFormat
        get() =
            when (this) {
                NONE -> DateFormat.NONE
                RELATIVE -> DateFormat.RELATIVE
                FULL -> DateFormat.MEDIUM
            }
}

val NotesPreferences.cardDate: CardDate
    get() = CardDate.of(showDateOnCards.value, cardDateRelative.value)
