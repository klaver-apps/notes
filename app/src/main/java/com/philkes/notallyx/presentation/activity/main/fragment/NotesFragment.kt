package com.philkes.notallyx.presentation.activity.main.fragment

import android.app.Activity.RESULT_OK
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.navigation.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SortedListAdapterCallback
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import com.google.android.material.snackbar.Snackbar
import com.philkes.notallyx.R
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Item
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.databinding.FragmentNotesBinding
import com.philkes.notallyx.presentation.activity.main.MainActivity
import com.philkes.notallyx.presentation.activity.main.fragment.SearchFragment.Companion.EXTRA_INITIAL_FOLDER
import com.philkes.notallyx.presentation.activity.main.fragment.SearchFragment.Companion.EXTRA_INITIAL_LABEL
import com.philkes.notallyx.presentation.activity.note.EditActivity
import com.philkes.notallyx.presentation.activity.note.EditActivity.Companion.EXTRA_FOLDER_FROM
import com.philkes.notallyx.presentation.activity.note.EditActivity.Companion.EXTRA_FOLDER_TO
import com.philkes.notallyx.presentation.activity.note.EditActivity.Companion.EXTRA_NOTE_ID
import com.philkes.notallyx.presentation.activity.note.EditActivity.Companion.EXTRA_SELECTED_BASE_NOTE
import com.philkes.notallyx.presentation.activity.note.EditListActivity
import com.philkes.notallyx.presentation.activity.note.EditNoteActivity
import com.philkes.notallyx.presentation.activity.note.reminders.RemindersActivity
import com.philkes.notallyx.presentation.getQuantityString
import com.philkes.notallyx.presentation.hideKeyboard
import com.philkes.notallyx.presentation.movedToResId
import com.philkes.notallyx.presentation.repeatOnLifecycleScope
import com.philkes.notallyx.presentation.showKeyboard
import com.philkes.notallyx.presentation.view.main.BaseNoteAdapter
import com.philkes.notallyx.presentation.view.main.BaseNoteVHPreferences
import com.philkes.notallyx.presentation.view.main.createCallback
import com.philkes.notallyx.presentation.view.misc.ItemListener
import com.philkes.notallyx.presentation.viewmodel.main.fragment.NotesFragmentViewModel
import com.philkes.notallyx.presentation.viewmodel.preference.NotesView
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.activityViewModel

abstract class NotesFragment : Fragment(), ItemListener {

    protected var notesAdapter: BaseNoteAdapter? = null
    private lateinit var openNoteActivityResultLauncher: ActivityResultLauncher<Intent>
    private var lastSelectedNotePosition = -1

    internal var binding: FragmentNotesBinding? = null

    internal val model: NotesFragmentViewModel by activityViewModel()

    override fun onDestroyView() {
        super.onDestroyView()
        binding = null
        notesAdapter = null
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val layoutManager = binding?.MainListView?.layoutManager as? LinearLayoutManager
        if (layoutManager != null) {
            val firstVisiblePosition = layoutManager.findFirstVisibleItemPosition()
            if (firstVisiblePosition != RecyclerView.NO_POSITION) {
                val firstVisibleView = layoutManager.findViewByPosition(firstVisiblePosition)
                val offset = firstVisibleView?.top ?: 0
                outState.putInt(EXTRA_SCROLL_POS, firstVisiblePosition)
                outState.putInt(EXTRA_SCROLL_OFFSET, offset)
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding?.setEmptyState(getBackground(), getEmptyTitle(), getEmptyMessage())

        setupAdapter()
        setupRecyclerView()
        setupObserver()
        setupSearch()

        setupActivityResultLaunchers()

        savedInstanceState?.let { bundle ->
            val scrollPosition = bundle.getInt(EXTRA_SCROLL_POS, -1)
            val scrollOffset = bundle.getInt(EXTRA_SCROLL_OFFSET, 0)
            if (scrollPosition > -1) {
                binding?.MainListView?.post {
                    val layoutManager = binding?.MainListView?.layoutManager as? LinearLayoutManager
                    layoutManager?.scrollToPositionWithOffset(scrollPosition, scrollOffset)
                }
            }
        }
    }

    private fun setupActivityResultLaunchers() {
        openNoteActivityResultLauncher =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                if (result.resultCode == RESULT_OK) {
                    // If a note has been moved inside of EditActivity
                    // present snackbar to undo it
                    val data = result.data
                    val id = data?.getLongExtra(EXTRA_NOTE_ID, -1)
                    if (id != null) {
                        val folderFrom = Folder.valueOf(data.getStringExtra(EXTRA_FOLDER_FROM)!!)
                        val folderTo = Folder.valueOf(data.getStringExtra(EXTRA_FOLDER_TO)!!)
                        Snackbar.make(
                                binding!!.root,
                                requireContext().getQuantityString(folderTo.movedToResId(), 1),
                                Snackbar.LENGTH_SHORT,
                            )
                            .apply {
                                setAction(R.string.undo) {
                                    model.moveBaseNotes(longArrayOf(id), folderFrom)
                                }
                            }
                            .show()
                    }
                }
            }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View? {
        setHasOptionsMenu(true)
        binding = FragmentNotesBinding.inflate(inflater)
        return binding?.root
    }

    // See [RecyclerView.ViewHolder.getAdapterPosition]
    override fun onClick(position: Int) {
        if (position != -1) {
            notesAdapter?.getItem(position)?.let { item ->
                if (item is BaseNote) {
                    if (model.actionMode.isEnabled()) {
                        handleNoteSelection(item.id, position, item)
                    } else {
                        when (item.type) {
                            Type.NOTE -> goToActivity(EditNoteActivity::class.java, item)
                            Type.LIST -> goToActivity(EditListActivity::class.java, item)
                        }
                    }
                }
            }
        }
    }

    override fun onReminderClick(position: Int) {
        if (model.actionMode.isEnabled()) {
            onClick(position)
            return
        }
        if (position != -1) {
            notesAdapter?.getItem(position)?.let { item ->
                if (item is BaseNote) {
                    val intent =
                        Intent(requireContext(), RemindersActivity::class.java).apply {
                            putExtra(RemindersActivity.NOTE_ID, item.id)
                        }
                    startActivity(intent)
                }
            }
        }
    }

    override fun onLongClick(position: Int) {
        if (position != -1) {
            if (model.actionMode.selectedNotes.isNotEmpty()) {
                if (lastSelectedNotePosition > position) {
                        position..lastSelectedNotePosition
                    } else {
                        lastSelectedNotePosition..position
                    }
                    .forEach { pos ->
                        notesAdapter!!.getItem(pos)?.let { item ->
                            if (item is BaseNote) {
                                if (!model.actionMode.selectedNotes.contains(item.id)) {
                                    handleNoteSelection(item.id, pos, item)
                                }
                            }
                        }
                    }
            } else {
                notesAdapter?.getItem(position)?.let { item ->
                    if (item is BaseNote) {
                        handleNoteSelection(item.id, position, item)
                    }
                }
            }
        }
    }

    private fun setupSearch() {
        binding?.EnterSearchKeyword?.apply {
            setText(model.keyword)
            val navController = findNavController()
            navController.addOnDestinationChangedListener { controller, destination, arguments ->
                if (destination.id == R.id.Search) {
                    // Always show search bar in Search fragment
                    binding?.EnterSearchKeywordLayout?.visibility = View.VISIBLE
                    requestFocus()
                    activity?.showKeyboard(this)
                    notesAdapter?.setSearchKeyword(model.keyword)
                } else {
                    // In other fragments the search is opened from the top bar
                    binding?.EnterSearchKeywordLayout?.visibility = View.GONE
                    setText("")
                    clearFocus()
                    activity?.hideKeyboard(this)
                    notesAdapter?.setSearchKeyword("")
                }
            }
            doAfterTextChanged { text ->
                val isSearchFragment = navController.currentDestination?.id == R.id.Search
                if (isSearchFragment) {
                    val newKeyword = text?.toString().orEmpty()
                    if (model.keyword != newKeyword) {
                        model.keyword = newKeyword
                    }
                }
                if (text?.isNotEmpty() == true && !isSearchFragment) {
                    setText("")
                    model.keyword = text.toString()
                    navController.navigate(
                        R.id.Search,
                        Bundle().apply {
                            putSerializable(EXTRA_INITIAL_FOLDER, model.folder.value)
                            putSerializable(EXTRA_INITIAL_LABEL, model.currentLabel)
                        },
                    )
                }
                this@NotesFragment.binding?.MainListView?.apply {
                    postOnAnimationDelayed({ scrollToPosition(0) }, 10)
                }
            }
        }
    }

    private fun handleNoteSelection(id: Long, position: Int, baseNote: BaseNote) {
        if (model.actionMode.selectedNotes.contains(id)) {
            model.actionMode.remove(id)
        } else {
            model.actionMode.add(id, baseNote)
            lastSelectedNotePosition = position
        }
        notesAdapter?.notifyItemChanged(position, 0)
    }

    private fun setupAdapter() {
        notesAdapter =
            with(model.preferences) {
                BaseNoteAdapter(
                    model.actionMode.selectedIds,
                    dateFormatOverview.value,
                    timeFormatOverview.value,
                    notesAdapterSortCallback(),
                    BaseNoteVHPreferences(
                        textSizeOverview.value,
                        maxItems.value,
                        maxLines.value,
                        maxTitle.value,
                        labelTagsHiddenInOverview.value,
                        imagesHiddenInOverview.value,
                        notesSorting.value.sortedBy,
                        showDateOnCards.value,
                    ),
                    model.imageRoot,
                    this@NotesFragment,
                    reminderRows = useReminderRows(),
                )
            }

        notesAdapter?.registerAdapterDataObserver(
            object : RecyclerView.AdapterDataObserver() {
                override fun onItemRangeInserted(positionStart: Int, itemCount: Int) {
                    if (itemCount > 0 && shouldScrollToInsertedItems()) {
                        binding?.MainListView?.scrollToPosition(positionStart)
                    }
                }
            }
        )
        binding?.MainListView?.apply {
            adapter = notesAdapter
            setHasFixedSize(false)
            addOnScrollListener(
                object : RecyclerView.OnScrollListener() {
                    override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                        (activity as? MainActivity)?.onNotesScrolled(dy)
                    }
                }
            )
        }
        model.actionMode.addListener = { notesAdapter?.notifyDataSetChanged() }
        if (activity is MainActivity) {
            (activity as MainActivity).getCurrentFragmentNotes = {
                notesAdapter?.currentList?.filterIsInstance<BaseNote>()
            }
        }
    }

    protected open fun notesAdapterSortCallback():
        (BaseNoteAdapter) -> SortedListAdapterCallback<Item> = { adapter ->
        model.preferences.notesSorting.value.createCallback(adapter)
    }

    private fun setupObserver() {
        var lastSubmittedList: List<Item>? = null
        var currentAppliedSort = model.preferences.notesSorting.value

        viewLifecycleOwner.repeatOnLifecycleScope {
            launch {
                getFlow().collect { list ->
                    // The view of a screen being left keeps its content during the transition
                    if (isRemoving) return@collect
                    if (list != lastSubmittedList) {
                        lastSubmittedList = list
                        notesAdapter?.submitList(list)
                    }
                    binding?.EmptyState?.isVisible = list.isEmpty()
                    onListSubmitted()
                }
            }
            launch {
                model.preferences.notesSorting.flow.collect { notesSort ->
                    if (notesSort != currentAppliedSort) {
                        currentAppliedSort = notesSort
                        notesAdapter?.setNotesSort(notesSort)
                    }
                }
            }
            launch {
                // Not selected notes are dimmed while selecting
                var wasEnabled = model.actionMode.isEnabled()
                model.actionMode.enabled.collect { enabled ->
                    if (enabled != wasEnabled) {
                        wasEnabled = enabled
                        notesAdapter?.let { it.notifyItemRangeChanged(0, it.itemCount, 0) }
                    }
                }
            }
            launch {
                model.actionMode.closeListener.collect { event ->
                    event?.handle { ids ->
                        notesAdapter?.currentList?.forEachIndexed { index, item ->
                            if (item is BaseNote && ids.contains(item.id)) {
                                notesAdapter?.notifyItemChanged(index, 0)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun setupRecyclerView() {
        binding?.MainListView?.layoutManager =
            createLayoutManager(model.preferences.notesView.value)
        // The view can be toggled from the search bar of the notes overview
        viewLifecycleOwner.repeatOnLifecycleScope {
            model.preferences.notesView.flow.collect { notesView ->
                val listView = binding?.MainListView ?: return@collect
                val isGrid = listView.layoutManager is StaggeredGridLayoutManager
                if (isGrid != (notesView == NotesView.GRID)) {
                    listView.layoutManager = createLayoutManager(notesView)
                }
            }
        }
    }

    private fun createLayoutManager(notesView: NotesView): RecyclerView.LayoutManager =
        if (notesView == NotesView.GRID) {
            StaggeredGridLayoutManager(2, RecyclerView.VERTICAL)
        } else LinearLayoutManager(requireContext())

    private fun goToActivity(activity: Class<*>, baseNote: BaseNote) {
        val intent = Intent(requireContext(), activity)
        intent.putExtra(EXTRA_SELECTED_BASE_NOTE, baseNote.id)
        // If launched from Search fragment with a non-empty keyword, pass it to the editor to
        // auto-highlight
        val isInSearch = view?.findNavController()?.currentDestination?.id == R.id.Search
        if (isInSearch && model.keyword.isNotBlank()) {
            intent.putExtra(EditActivity.EXTRA_INITIAL_SEARCH_QUERY, model.keyword)
        }
        openNoteActivityResultLauncher.launch(intent)
    }

    abstract fun getBackground(): Int

    /** Title of the empty state, displayed when there is no note. */
    abstract fun getEmptyTitle(): String

    /** Optional explanation displayed below [getEmptyTitle]. */
    open fun getEmptyMessage(): String? = null

    /** Whether the list should scroll to newly inserted items (e.g. a newly created note). */
    protected open fun shouldScrollToInsertedItems() = true

    /** Called every time a list emitted by [getFlow] has been handed to the adapter. */
    protected open fun onListSubmitted() {}

    abstract fun getFlow(): Flow<List<Item>>

    /** Whether the notes are displayed as reminder rows instead of cards. */
    protected open fun useReminderRows() = false

    open fun prepareNewNoteIntent(intent: Intent): Intent {
        return intent
    }

    companion object {
        private const val EXTRA_SCROLL_POS = "notallyx.intent.extra.SCROLL_POS"
        private const val EXTRA_SCROLL_OFFSET = "notallyx.intent.extra.SCROLL_OFFSET"
    }
}

/** Updates the empty state (icon, title and optional message) of the notes list. */
internal fun FragmentNotesBinding.setEmptyState(iconResId: Int, title: String, message: String?) {
    ImageView.setImageResource(iconResId)
    EmptyTitle.text = title
    EmptyMessage.text = message
    EmptyMessage.isVisible = !message.isNullOrEmpty()
}
