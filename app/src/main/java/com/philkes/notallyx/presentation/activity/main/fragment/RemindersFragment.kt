package com.philkes.notallyx.presentation.activity.main.fragment

import android.os.Bundle
import android.view.View
import androidx.recyclerview.widget.SortedListAdapterCallback
import com.philkes.notallyx.R
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Header
import com.philkes.notallyx.data.model.Item
import com.philkes.notallyx.data.model.hasAnyUpcomingNotifications
import com.philkes.notallyx.presentation.repeatOnLifecycleScope
import com.philkes.notallyx.presentation.view.main.BaseNoteAdapter
import com.philkes.notallyx.presentation.view.main.sorting.BaseNoteLastNotificationSort
import com.philkes.notallyx.presentation.view.main.sorting.BaseNoteMostRecentNotificationSort
import com.philkes.notallyx.presentation.view.main.sorting.BaseNoteReminderPeriodSort
import com.philkes.notallyx.presentation.view.main.sorting.ReminderPeriod
import com.philkes.notallyx.presentation.view.main.sorting.reminderPeriod
import com.philkes.notallyx.presentation.viewmodel.main.fragment.RemindersViewModel
import com.philkes.notallyx.presentation.viewmodel.preference.SortDirection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel

class RemindersFragment : NotesFragment() {
    private val remindersViewModel: RemindersViewModel by viewModel()
    private val currentReminderNotes = MutableStateFlow<List<Item>>(emptyList())
    private val allReminderNotes: StateFlow<List<Item>> by lazy { remindersViewModel.reminderNotes }
    private var filterMode = FilterOptions.UPCOMING

    /** Headers of the periods ("Today", "Tomorrow", …) of the upcoming reminders. */
    private var periodHeaders: Map<Header, ReminderPeriod> = emptyMap()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        currentReminderNotes.value = allReminderNotes.value
        binding?.ReminderFilter?.visibility = View.VISIBLE
        // Title in the content, below an empty toolbar
        binding?.ScreenTitle?.apply {
            setText(R.string.reminders)
            visibility = View.VISIBLE
        }
        viewLifecycleOwner.repeatOnLifecycleScope {
            launch { allReminderNotes.collect { _ -> applyFilter(filterMode) } }
        }
        binding?.ReminderFilter?.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            filterMode =
                when (checkedId) {
                    R.id.elapsed -> FilterOptions.ELAPSED
                    R.id.upcoming -> FilterOptions.UPCOMING
                    else -> FilterOptions.ALL
                }
            applyFilter(filterMode)
        }
    }

    override fun getBackground(): Int = R.drawable.notifications

    override fun getEmptyTitle() = getString(R.string.empty_reminders_title)

    override fun getFlow(): Flow<List<Item>> = currentReminderNotes

    // The time of the reminder comes first, as rows rather than cards
    override fun useReminderRows() = true

    override fun notesAdapterSortCallback(): (BaseNoteAdapter) -> SortedListAdapterCallback<Item> =
        { adapter ->
            when (filterMode) {
                FilterOptions.UPCOMING -> BaseNoteReminderPeriodSort(adapter, periodHeaders)
                FilterOptions.ELAPSED -> BaseNoteLastNotificationSort(adapter, SortDirection.DESC)
                FilterOptions.ALL -> BaseNoteMostRecentNotificationSort(adapter, SortDirection.DESC)
            }
        }

    fun applyFilter(filterOptions: FilterOptions) {
        val items: List<Item> = allReminderNotes.value
        val filteredList: List<Item> =
            when (filterOptions) {
                FilterOptions.ALL -> {
                    items
                }
                FilterOptions.UPCOMING -> {
                    // Grouped by period, without the "Pinned" / "Others" sections
                    val notes =
                        items.filterIsInstance<BaseNote>().filter {
                            it.reminders.hasAnyUpcomingNotifications()
                        }
                    periodHeaders =
                        notes
                            .mapNotNull { it.reminderPeriod }
                            .distinct()
                            .associateBy { period -> Header(getString(period.labelResId)) }
                    periodHeaders.keys.toList() + notes
                }
                FilterOptions.ELAPSED -> {
                    items.filter { it is BaseNote && !it.reminders.hasAnyUpcomingNotifications() }
                }
            }
        notesAdapter?.setNotesSortCallback(notesAdapterSortCallback())
        currentReminderNotes.value = filteredList
    }
}

enum class FilterOptions {
    UPCOMING,
    ELAPSED,
    ALL,
}
