package com.klaver.notes.presentation.activity.main.fragment

import android.graphics.Typeface
import android.os.Bundle
import android.os.Parcelable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.View
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.activity.main.MainActivity
import com.klaver.notes.presentation.repeatOnLifecycleScope
import com.klaver.notes.presentation.viewmodel.main.fragment.NotesViewModel
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel

class NotesOverviewFragment : NotesFragment() {

    private val notesViewModel: NotesViewModel by viewModel()

    /** Scroll state of each tab, restored when switching back to it. */
    private val scrollStates = mutableMapOf<Type, Parcelable>()
    /** Type whose notes are currently displayed in the list. */
    private var displayedType: Type? = null
    /** Type of the tab being switched to, until its notes have been submitted to the adapter. */
    private var pendingType: Type? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        model.setFolder(Folder.NOTES)
        setupTabs()
    }

    override fun onDestroyView() {
        // the selector belongs to the activity (app bar), it outlives this view
        tabs?.root?.clearOnButtonCheckedListeners()
        tabs?.OverviewTabNotes?.setOnClickListener(null)
        tabs?.OverviewTabLists?.setOnClickListener(null)
        super.onDestroyView()
        displayedType = null
        pendingType = null
    }

    /** Set when a segment has just been checked, to tell it apart from a tap on the checked one */
    private var segmentJustChecked = false

    /**
     * Notes / Lists selector, in the app bar of the activity so that it is folded with the large
     * title when the list scrolls (its visibility follows the destination, see MainActivity).
     */
    private val tabs
        get() = (activity as? MainActivity)?.binding?.OverviewTabs

    private fun setupTabs() {
        val tabs = tabs?.root ?: return
        tabs.clearOnButtonCheckedListeners()
        selectTab(notesViewModel.selectedType.value)
        tabs.addOnButtonCheckedListener { _, checkedId, isChecked ->
            val type = typeOf(checkedId)
            updateCheckedIcon(checkedId, isChecked)
            if (!isChecked || type == notesViewModel.selectedType.value)
                return@addOnButtonCheckedListener
            segmentJustChecked = true
            if (model.actionMode.isEnabled()) {
                model.actionMode.close(true)
            }
            // Remembers the scroll position of the list being left
            displayedType?.let { displayed ->
                binding?.MainListView?.layoutManager?.onSaveInstanceState()?.let {
                    scrollStates[displayed] = it
                }
            }
            notesViewModel.selectType(type)
        }
        TAB_TYPES.forEach { type ->
            segmentOf(type)?.setOnClickListener {
                // Tapping the already selected segment scrolls back to the top
                if (!segmentJustChecked) binding?.MainListView?.smoothScrollToPosition(0)
                segmentJustChecked = false
            }
        }
        viewLifecycleOwner.repeatOnLifecycleScope {
            launch {
                notesViewModel.counts.collect { counts ->
                    TAB_TYPES.forEach { type ->
                        segmentOf(type)?.text = type.tabText(counts[type] ?: 0)
                    }
                }
            }
            notesViewModel.selectedType.collect { type ->
                selectTab(type)
                binding?.setEmptyState(
                    type.background(),
                    getString(type.emptyTitle()),
                    getString(type.emptyMessage()),
                )
            }
        }
    }

    private fun segmentOf(type: Type): MaterialButton? =
        when (type) {
            Type.NOTE -> tabs?.OverviewTabNotes
            Type.LIST -> tabs?.OverviewTabLists
        }

    private fun typeOf(segmentId: Int) =
        if (segmentId == R.id.OverviewTabLists) Type.LIST else Type.NOTE

    /** The checked segment displays a check mark, like Material 3 segmented buttons. */
    private fun updateCheckedIcon(segmentId: Int, isChecked: Boolean) {
        tabs?.root?.findViewById<MaterialButton>(segmentId)?.icon =
            if (isChecked) ContextCompat.getDrawable(requireContext(), R.drawable.check) else null
    }

    private fun selectTab(type: Type) {
        val segment = segmentOf(type) ?: return
        if (!segment.isChecked) {
            tabs?.root?.check(segment.id)
        } else {
            updateCheckedIcon(segment.id, true)
        }
    }

    override fun getFlow() =
        notesViewModel.baseNotes
            .filterNotNull()
            .onEach { (type, _) ->
                if (displayedType == null) {
                    displayedType = type
                } else if (type != displayedType) {
                    pendingType = type
                }
            }
            .map { (_, items) -> items }

    // When switching tabs the whole list is replaced, do not jump to the "inserted" items
    override fun shouldScrollToInsertedItems() = pendingType == null

    override fun onListSubmitted() {
        val type = pendingType ?: return
        pendingType = null
        displayedType = type
        val layoutManager = binding?.MainListView?.layoutManager ?: return
        val scrollState = scrollStates[type]
        if (scrollState != null) {
            layoutManager.onRestoreInstanceState(scrollState)
        } else {
            layoutManager.scrollToPosition(0)
        }
    }

    override fun getBackground() = notesViewModel.selectedType.value.background()

    override fun getEmptyTitle() = getString(notesViewModel.selectedType.value.emptyTitle())

    override fun getEmptyMessage() = getString(notesViewModel.selectedType.value.emptyMessage())

    private fun Type.emptyTitle() =
        when (this) {
            Type.NOTE -> R.string.empty_notes_title
            Type.LIST -> R.string.empty_lists_title
        }

    private fun Type.emptyMessage() =
        when (this) {
            Type.NOTE -> R.string.empty_notes_message
            Type.LIST -> R.string.empty_lists_message
        }

    /** Tab title followed by a discreet count of its notes. */
    private fun Type.tabText(count: Int): CharSequence {
        val title = getString(tabTitle())
        if (count == 0) return title
        return SpannableStringBuilder(title).apply {
            append("  ")
            val start = length
            append(count.toString())
            setSpan(RelativeSizeSpan(0.88f), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(
                StyleSpan(Typeface.NORMAL),
                start,
                length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
        }
    }

    private fun Type.tabTitle() =
        when (this) {
            Type.NOTE -> CommonsR.string.notes
            Type.LIST -> R.string.lists
        }

    private fun Type.background() =
        when (this) {
            Type.NOTE -> R.drawable.notebook
            Type.LIST -> R.drawable.checkbox
        }

    companion object {
        private val TAB_TYPES = listOf(Type.NOTE, Type.LIST)
    }
}
