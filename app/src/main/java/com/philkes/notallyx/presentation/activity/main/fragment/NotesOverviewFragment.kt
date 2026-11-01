package com.philkes.notallyx.presentation.activity.main.fragment

import android.os.Bundle
import android.view.View
import com.google.android.material.tabs.TabLayout
import com.philkes.notallyx.R
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.presentation.repeatOnLifecycleScope
import com.philkes.notallyx.presentation.viewmodel.main.fragment.NotesViewModel
import org.koin.androidx.viewmodel.ext.android.viewModel

class NotesOverviewFragment : NotesFragment() {

    private val notesViewModel: NotesViewModel by viewModel()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        model.setFolder(Folder.NOTES)
        setupTabs()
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
                    binding?.MainListView?.scrollToPosition(0)
                }

                override fun onTabUnselected(tab: TabLayout.Tab) {}

                override fun onTabReselected(tab: TabLayout.Tab) {
                    binding?.MainListView?.smoothScrollToPosition(0)
                }
            }
        )
        viewLifecycleOwner.repeatOnLifecycleScope {
            notesViewModel.selectedType.collect { type ->
                selectTab(tabs, type)
                binding?.ImageView?.setImageResource(type.background())
            }
        }
    }

    private fun selectTab(tabs: TabLayout, type: Type) {
        val index = TAB_TYPES.indexOf(type)
        if (index != -1 && tabs.selectedTabPosition != index) {
            tabs.getTabAt(index)?.select()
        }
    }

    override fun getFlow() = notesViewModel.baseNotes

    override fun getBackground() = notesViewModel.selectedType.value.background()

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
