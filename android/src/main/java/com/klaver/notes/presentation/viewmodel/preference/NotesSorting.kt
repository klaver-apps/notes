package com.klaver.notes.presentation.viewmodel.preference

import android.content.Context
import android.content.SharedPreferences
import android.content.SharedPreferences.Editor
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R

class NotesSortPreference(sharedPreferences: SharedPreferences) :
    BasePreference<NotesSort>(sharedPreferences, NotesSort(), R.string.notes_sorted_by) {

    override fun getValue(sharedPreferences: SharedPreferences): NotesSort {
        val sortedByName = sharedPreferences.getString(SORTED_BY_KEY, null)
        val sortedBy =
            sortedByName?.let {
                try {
                    NotesSortBy.fromValue(sortedByName)
                } catch (e: Exception) {
                    defaultValue.sortedBy
                }
            } ?: defaultValue.sortedBy
        val sortDirectionName = sharedPreferences.getString(SORT_DIRECTION_KEY, null)
        val sortDirection =
            sortDirectionName?.let {
                try {
                    SortDirection.valueOf(sortDirectionName)
                } catch (e: Exception) {
                    defaultValue.sortDirection
                }
            } ?: defaultValue.sortDirection
        return NotesSort(sortedBy, sortDirection)
    }

    override val storedTypes
        get() = mapOf(SORTED_BY_KEY to StoredType.STRING, SORT_DIRECTION_KEY to StoredType.STRING)

    override fun Editor.put(value: NotesSort) {
        putString(SORTED_BY_KEY, value.sortedBy.value)
        putString(SORT_DIRECTION_KEY, value.sortDirection.name)
    }

    companion object {
        const val SORTED_BY_KEY = "notesSorting"
        const val SORT_DIRECTION_KEY = "notesSortingDirection"
    }
}

enum class SortDirection(val textResId: Int, val iconResId: Int) {
    ASC(CommonsR.string.ascending, R.drawable.arrow_upward),
    DESC(CommonsR.string.descending, R.drawable.arrow_downward),
}

enum class NotesSortBy(val textResId: Int, val iconResId: Int, val value: String) {
    TITLE(CommonsR.string.title, R.drawable.sort_by_alpha, "autoSortByTitle"),
    CREATION_DATE(R.string.creation_date, R.drawable.calendar_add_on, "autoSortByCreationDate"),
    MODIFIED_DATE(R.string.modified_date, R.drawable.edit_calendar, "autoSortByModifiedDate"),
    COLOR(R.string.color, R.drawable.change_color, "autoSortByColor");

    companion object {
        fun fromValue(value: String): NotesSortBy? {
            return entries.find { it.value == value }
        }
    }
}

data class NotesSort(
    val sortedBy: NotesSortBy = NotesSortBy.CREATION_DATE,
    val sortDirection: SortDirection = SortDirection.DESC,
) : TextProvider {
    override fun getText(context: Context): String {
        return "${context.getString(sortedBy.textResId)} (${context.getString(sortDirection.textResId)})"
    }
}

/**
 * Criteria in the order of the "View" menu of the overview: the most useful first (dates), then
 * title and color. The order of [NotesSortBy] itself is left unchanged.
 */
val NOTES_SORT_BY_MENU_ORDER =
    listOf(
        NotesSortBy.MODIFIED_DATE,
        NotesSortBy.CREATION_DATE,
        NotesSortBy.TITLE,
        NotesSortBy.COLOR,
    )

/** Label of the criterion in the "View" menu of the overview ("Modification date"). */
val NotesSortBy.labelResId: Int
    get() =
        when (this) {
            NotesSortBy.TITLE -> CommonsR.string.title
            NotesSortBy.CREATION_DATE -> R.string.sort_creation_date
            NotesSortBy.MODIFIED_DATE -> R.string.sort_modified_date
            NotesSortBy.COLOR -> R.string.color
        }

/** Short description of the sort, displayed next to the "Others" header ("by title"). */
val NotesSortBy.infoResId: Int
    get() =
        when (this) {
            NotesSortBy.TITLE -> R.string.sort_info_title
            NotesSortBy.CREATION_DATE -> R.string.sort_info_creation_date
            NotesSortBy.MODIFIED_DATE -> R.string.sort_info_modified_date
            NotesSortBy.COLOR -> R.string.sort_info_color
        }

/** Direction applied when choosing a criterion: newest first for dates, A → Z otherwise. */
val NotesSortBy.defaultDirection: SortDirection
    get() =
        when (this) {
            NotesSortBy.CREATION_DATE,
            NotesSortBy.MODIFIED_DATE -> SortDirection.DESC
            NotesSortBy.TITLE,
            NotesSortBy.COLOR -> SortDirection.ASC
        }

/** Labels of both directions, which depend on the criterion ("Newest first", "A → Z"). */
fun NotesSortBy.directionLabels(): List<Pair<SortDirection, Int>> =
    when (this) {
        NotesSortBy.CREATION_DATE,
        NotesSortBy.MODIFIED_DATE ->
            listOf(
                SortDirection.DESC to R.string.sort_newest_first,
                SortDirection.ASC to R.string.sort_oldest_first,
            )
        NotesSortBy.TITLE ->
            listOf(SortDirection.ASC to R.string.sort_a_z, SortDirection.DESC to R.string.sort_z_a)
        NotesSortBy.COLOR ->
            listOf(
                SortDirection.ASC to R.string.sort_palette_order,
                SortDirection.DESC to R.string.sort_reverse_order,
            )
    }
