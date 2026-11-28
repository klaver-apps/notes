package com.klaver.notes.presentation.activity.main.fragment

import android.os.Bundle
import android.view.View
import androidx.core.os.BundleCompat
import androidx.core.view.isVisible
import com.klaver.notes.R
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Item
import com.klaver.notes.data.model.isEmpty
import com.klaver.notes.presentation.activity.main.MainActivity
import com.klaver.notes.presentation.repeatOnLifecycleScope
import com.klaver.notes.presentation.viewmodel.main.fragment.NotesFragmentViewModel
import kotlinx.coroutines.launch

/**
 * Results of the search. Its field is in the search bar of [MainActivity] (the same pill as on the
 * notes overview), which updates [NotesFragmentViewModel.keyword].
 */
class SearchFragment : NotesFragment() {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val initialFolder = arguments?.let {
            BundleCompat.getSerializable(it, EXTRA_INITIAL_FOLDER, Folder::class.java)
        }
        binding?.ChipGroup?.visibility = View.VISIBLE
        binding?.MainListView?.scrollIndicators = View.SCROLL_INDICATOR_TOP
        super.onViewCreated(view, savedInstanceState)
        // Once the list has been laid out, which takes the focus when its view is added
        view.post { (activity as? MainActivity)?.focusSearchField() }

        val initialLabel = arguments?.getString(EXTRA_INITIAL_LABEL)
        model.currentLabel = initialLabel
        // Searched among the hidden notes when opened from them
        val hidden = showsHiddenNotes
        if (initialLabel?.isEmpty() == true) {
            val checked =
                when (initialFolder ?: model.folder.value) {
                    Folder.NOTES -> R.id.Notes
                    Folder.DELETED -> R.id.Deleted
                    Folder.ARCHIVED -> R.id.Archived
                }

            binding?.ChipGroup?.apply {
                setOnCheckedStateChangeListener { _, checkedId ->
                    when (checkedId.first()) {
                        R.id.Notes -> model.setFolder(Folder.NOTES, hidden)
                        R.id.Deleted -> model.setFolder(Folder.DELETED, hidden)
                        R.id.Archived -> model.setFolder(Folder.ARCHIVED, hidden)
                    }
                }
                check(checked)
                isVisible = true
            }
        } else binding?.ChipGroup?.isVisible = false

        var displayedKeyword = model.keyword
        viewLifecycleOwner.repeatOnLifecycleScope {
            launch {
                getFlow().collect { items ->
                    model.actionMode.updateSelected(
                        items.filterIsInstance<BaseNote>().map { it.id }
                    )
                    notesAdapter?.setSearchKeyword(model.keyword)
                    // The best results of a new keyword are at the top
                    if (model.keyword != displayedKeyword) {
                        displayedKeyword = model.keyword
                        binding?.MainListView?.apply {
                            postOnAnimationDelayed({ scrollToPosition(0) }, 10)
                        }
                    }
                }
            }
            launch {
                // The results of another keyword may be the same list, not given again: the cards
                // of the documents found by the text of their pages show the new one all the same
                // (21b, A12)
                model.searchResults?.keyword?.collect {
                    notesAdapter?.setSearchKeyword(model.keyword)
                }
            }
            launch {
                model.searchResults?.isLoading?.collect { isLoading ->
                    // Leaving the search: its view fades out as it is, without its empty state
                    if (isRemoving) return@collect
                    binding?.EmptyState?.isVisible = !isLoading && model.searchResults.isEmpty
                    binding?.EmptyTitle?.text = getEmptyTitle()
                    binding?.LoadingProgress?.isVisible = isLoading
                }
            }
        }
    }

    // An empty keyword lists all notes: they are loaded asynchronously, the initial empty list is
    // not displayed
    override fun isReadyToBeShown(list: List<Item>) = list.isNotEmpty()

    override fun getBackground() = R.drawable.search

    override fun getEmptyTitle() =
        if (model.keyword.isBlank()) getString(R.string.empty_search_no_keyword)
        else getString(R.string.empty_search_title, model.keyword)

    override fun getFlow() = model.searchResults!!.results

    companion object {
        const val EXTRA_INITIAL_FOLDER = "notallyx.intent.extra.INITIAL_FOLDER"
        const val EXTRA_INITIAL_LABEL = "notallyx.intent.extra.INITIAL_LABEL"
    }
}
