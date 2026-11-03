package com.klaver.notes.presentation.viewmodel.preference

import com.klaver.commons.R as CommonsR
import com.klaver.notes.R

/**
 * What the note cards of the overview display, as a preset of [NotesPreferences.maxTitle],
 * [NotesPreferences.maxLines], [NotesPreferences.maxItems],
 * [NotesPreferences.labelTagsHiddenInOverview] and [NotesPreferences.imagesHiddenInOverview]. Any
 * other combination is [CUSTOM].
 */
enum class CardDensity(
    val labelResId: Int,
    val descriptionResId: Int,
    val values: CardDensityValues?,
) {
    COMPACT(
        R.string.density_compact,
        R.string.density_compact_description,
        CardDensityValues(maxTitle = 1, maxLines = 3, maxItems = 3, hideLabels = true, true),
    ),
    NORMAL(
        R.string.density_normal,
        R.string.density_normal_description,
        CardDensityValues(maxTitle = 1, maxLines = 8, maxItems = 4, hideLabels = false, false),
    ),
    DETAILED(
        R.string.density_detailed,
        R.string.density_detailed_description,
        CardDensityValues(maxTitle = 2, maxLines = 10, maxItems = 10, hideLabels = false, false),
    ),
    CUSTOM(R.string.density_custom, R.string.density_custom_description, null);

    companion object {
        fun of(values: CardDensityValues): CardDensity =
            entries.firstOrNull { it.values == values } ?: CUSTOM
    }
}

data class CardDensityValues(
    val maxTitle: Int,
    val maxLines: Int,
    val maxItems: Int,
    val hideLabels: Boolean,
    val hideImages: Boolean,
)

val NotesPreferences.cardDensityValues: CardDensityValues
    get() =
        CardDensityValues(
            maxTitle.value,
            maxLines.value,
            maxItems.value,
            labelTagsHiddenInOverview.value,
            imagesHiddenInOverview.value,
        )

fun NotesPreferences.saveCardDensity(values: CardDensityValues) {
    maxTitle.save(values.maxTitle)
    maxLines.save(values.maxLines)
    maxItems.save(values.maxItems)
    labelTagsHiddenInOverview.save(values.hideLabels)
    imagesHiddenInOverview.save(values.hideImages)
}

/**
 * Date displayed on the note cards, as a combination of [NotesPreferences.showDateOnCards] and
 * [NotesPreferences.cardDateRelative]. The full date follows the format of the device.
 */
enum class CardDate(val labelResId: Int) {
    NONE(CommonsR.string.none),
    RELATIVE(R.string.card_date_relative),
    FULL(R.string.card_date_full);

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

fun NotesPreferences.saveCardDate(cardDate: CardDate) {
    when (cardDate) {
        CardDate.NONE -> showDateOnCards.save(false)
        CardDate.RELATIVE -> {
            showDateOnCards.save(true)
            cardDateRelative.save(true)
        }
        CardDate.FULL -> {
            showDateOnCards.save(true)
            cardDateRelative.save(false)
        }
    }
}
