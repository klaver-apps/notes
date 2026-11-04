package com.klaver.notes.presentation.activity.main.fragment

import androidx.core.os.bundleOf
import com.klaver.notes.R
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.main.fragment.NotesViewModel
import kotlinx.coroutines.flow.filterNotNull
import org.koin.androidx.viewmodel.ext.android.viewModel

/** Page of the notes overview displaying the notes of one [Type], see [NotesOverviewFragment]. */
class OverviewPageFragment : NotesFragment() {

    /** Shared by both pages, it belongs to the overview. */
    private val notesViewModel: NotesViewModel by
        viewModel(ownerProducer = { requireParentFragment() })

    private val type by lazy { Type.valueOf(requireArguments().getString(EXTRA_TYPE)!!) }

    override fun getFlow() = notesViewModel.notes.getValue(type).filterNotNull()

    // The overview waits for the notes of its displayed page before appearing
    override fun postponesEnter() = false

    override fun isCurrentPage() = (parentFragment as? NotesOverviewFragment)?.currentType == type

    fun scrollToTop() {
        binding?.MainListView?.smoothScrollToPosition(0)
    }

    override fun getBackground() =
        when (type) {
            Type.NOTE -> R.drawable.notebook
            Type.LIST -> R.drawable.checkbox
        }

    override fun getEmptyTitle() =
        getString(
            when (type) {
                Type.NOTE -> R.string.empty_notes_title
                Type.LIST -> R.string.empty_lists_title
            }
        )

    override fun getEmptyMessage() =
        getString(
            when (type) {
                Type.NOTE -> R.string.empty_notes_message
                Type.LIST -> R.string.empty_lists_message
            }
        )

    companion object {
        private const val EXTRA_TYPE = "notes.intent.extra.OVERVIEW_PAGE_TYPE"

        fun newInstance(type: Type) =
            OverviewPageFragment().apply { arguments = bundleOf(EXTRA_TYPE to type.name) }
    }
}
