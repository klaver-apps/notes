package com.philkes.notallyx.presentation.activity.main.fragment

import android.graphics.Typeface
import android.os.Bundle
import android.os.Parcelable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.View
import com.google.android.material.tabs.TabLayout
import com.philkes.notallyx.R
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.presentation.repeatOnLifecycleScope
import com.philkes.notallyx.presentation.viewmodel.main.fragment.NotesViewModel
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
        super.onDestroyView()
        displayedType = null
        pendingType = null
    }

    private fun setupTabs() {
        val tabs = binding?.OverviewTabs ?: return
        tabs.visibility = View.VISIBLE
        tabs.removeAllTabs()
        TAB_TYPES.forEach { type ->
            tabs.addTab(tabs.newTab().setText(type.tabTitle()).setTag(type), false)
        }
        selectTab(tabs, notesViewModel.selectedType.value)
        tabs.addOnTabSelectedListener(
            object : TabLayout.OnTabSelectedListener {
                override fun onTabSelected(tab: TabLayout.Tab) {
                    val type = tab.tag as? Type ?: return
                    if (model.actionMode.isEnabled()) {
                        model.actionMode.close(true)
                    }
                    notesViewModel.selectType(type)
                }

                override fun onTabUnselected(tab: TabLayout.Tab) {
                    val type = displayedType ?: return
                    binding?.MainListView?.layoutManager?.onSaveInstanceState()?.let {
                        scrollStates[type] = it
                    }
                }

                override fun onTabReselected(tab: TabLayout.Tab) {
                    binding?.MainListView?.smoothScrollToPosition(0)
                }
            }
        )
        viewLifecycleOwner.repeatOnLifecycleScope {
            launch {
                notesViewModel.counts.collect { counts ->
                    TAB_TYPES.forEachIndexed { index, type ->
                        tabs.getTabAt(index)?.text = type.tabText(counts[type] ?: 0)
                    }
                }
            }
            notesViewModel.selectedType.collect { type ->
                selectTab(tabs, type)
                binding?.setEmptyState(
                    type.background(),
                    getString(type.emptyTitle()),
                    getString(type.emptyMessage()),
                )
            }
        }
    }

    private fun selectTab(tabs: TabLayout, type: Type) {
        val index = TAB_TYPES.indexOf(type)
        if (index != -1 && tabs.selectedTabPosition != index) {
            tabs.getTabAt(index)?.select()
        }
    }

    override fun getFlow() =
        notesViewModel.baseNotes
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
            Type.NOTE -> R.string.notes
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
