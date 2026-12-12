package com.klaver.notes.presentation.activity.main.fragment

import android.app.Activity.RESULT_OK
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.navigation.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SortedListAdapterCallback
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import com.klaver.commons.extensions.showUndoSnackbar
import com.klaver.commons.helpers.ArdoiseColor
import com.klaver.commons.helpers.getArdoiseColor
import com.klaver.notes.R
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Header
import com.klaver.notes.data.model.Item
import com.klaver.notes.data.model.Type
import com.klaver.notes.databinding.FragmentNotesBinding
import com.klaver.notes.presentation.activity.main.MainActivity
import com.klaver.notes.presentation.activity.note.EditActivity
import com.klaver.notes.presentation.activity.note.EditActivity.Companion.EXTRA_FOLDER_FROM
import com.klaver.notes.presentation.activity.note.EditActivity.Companion.EXTRA_FOLDER_TO
import com.klaver.notes.presentation.activity.note.EditActivity.Companion.EXTRA_HIDDEN_TO
import com.klaver.notes.presentation.activity.note.EditActivity.Companion.EXTRA_MODIFIED_TIMESTAMP
import com.klaver.notes.presentation.activity.note.EditActivity.Companion.EXTRA_NOTE_EDITED
import com.klaver.notes.presentation.activity.note.EditActivity.Companion.EXTRA_NOTE_ID
import com.klaver.notes.presentation.activity.note.EditActivity.Companion.EXTRA_SELECTED_BASE_NOTE
import com.klaver.notes.presentation.activity.note.reminders.RemindersActivity
import com.klaver.notes.presentation.addFastScroll
import com.klaver.notes.presentation.getQuantityString
import com.klaver.notes.presentation.hiddenToResId
import com.klaver.notes.presentation.movedToResId
import com.klaver.notes.presentation.repeatOnLifecycleScope
import com.klaver.notes.presentation.undoSnackbarAnchor
import com.klaver.notes.presentation.view.main.BaseNoteAdapter
import com.klaver.notes.presentation.view.main.BaseNoteVHPreferences
import com.klaver.notes.presentation.view.main.createCallback
import com.klaver.notes.presentation.view.misc.ItemListener
import com.klaver.notes.presentation.view.misc.ListScrollHelper
import com.klaver.notes.presentation.view.misc.ListScrollMetrics
import com.klaver.notes.presentation.view.misc.SkippableItemAnimator
import com.klaver.notes.presentation.view.misc.StableStaggeredGridLayoutManager
import com.klaver.notes.presentation.viewmodel.main.fragment.NotesFragmentViewModel
import com.klaver.notes.presentation.viewmodel.preference.NotesView
import com.klaver.notes.presentation.viewmodel.preference.TimeFormat
import com.klaver.notes.presentation.viewmodel.preference.cardDate
import com.klaver.notes.utils.HomeScrollLog
import com.klaver.notes.utils.Probe
import com.klaver.notes.utils.editor
import com.klaver.notes.utils.security.HiddenNotes
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.activityViewModel

abstract class NotesFragment : Fragment(), ItemListener {

    protected var notesAdapter: BaseNoteAdapter? = null
    private lateinit var openNoteActivityResultLauncher: ActivityResultLauncher<Intent>
    private var lastSelectedNotePosition = -1
    private var resumedAt = 0L
    private var scrollToTopPending = false
    /** Whether a note opened from this list is being edited, see [EditActivity.isNoteChanged]. */
    private var isEditingNote = false
    /** Position (and offset) of the list before it went to its top for the edited note. */
    private var positionBeforeEdit: Pair<Int, Int>? = null
    private val clearScrollToTopPending = Runnable { scrollToTopPending = false }

    internal var binding: FragmentNotesBinding? = null

    internal val model: NotesFragmentViewModel by activityViewModel()

    /** Whether this screen displays the hidden notes (argument of the screen). */
    protected val showsHiddenNotes: Boolean
        get() = arguments?.getBoolean(HiddenNotes.EXTRA_HIDDEN, false) ?: false

    override fun onDestroyView() {
        super.onDestroyView()
        // Its cards go to the pool shared by the screens of the notes, for the screen that comes
        // back (see MainActivity.notesViewPool)
        binding?.MainListView?.adapter = null
        binding = null
        notesAdapter = null
    }

    override fun onResume() {
        super.onResume()
        resumedAt = SystemClock.uptimeMillis()
        // The displayed list receives the selection actions (two lists exist at once in the pages
        // of the overview, only the displayed one is resumed)
        model.actionMode.addListener = { notesAdapter?.notifyDataSetChanged() }
        (activity as? MainActivity)?.getCurrentFragmentNotes = {
            notesAdapter?.currentList?.filterIsInstance<BaseNote>()
        }
    }

    /**
     * Changes of the notes are not animated while this screen is hidden or coming back: a note
     * edited in another screen is displayed directly with its new content when going back, instead
     * of its card blinking or moving in front of the user.
     */
    private fun areItemAnimationsEnabled() =
        isResumed && SystemClock.uptimeMillis() - resumedAt > RETURN_TRANSITION_MS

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
        // The screen appears once its notes are displayed, instead of fading in empty and then
        // filling up (the previous screen stays visible meanwhile)
        if (postponesEnter()) {
            postponeEnterTransition(ENTER_POSTPONE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        }
        binding?.setEmptyState(getBackground(), getEmptyTitle(), getEmptyMessage())

        setupAdapter()
        setupFastScroll()
        setupRecyclerView()
        setupObserver()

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
                isEditingNote = false
                positionBeforeEdit = null
                val data = result.data
                if (result.resultCode == RESULT_OK && data != null) {
                    if (data.getBooleanExtra(EXTRA_NOTE_EDITED, false)) scrollToTopAfterEdit()
                    // If a note has been hidden (or shown again) inside of EditActivity, it left
                    // this list: present snackbar to undo it
                    if (data.hasExtra(EXTRA_HIDDEN_TO)) {
                        val id = data.getLongExtra(EXTRA_NOTE_ID, -1)
                        val hiddenTo = data.getBooleanExtra(EXTRA_HIDDEN_TO, false)
                        val activity = requireActivity()
                        activity.showUndoSnackbar(
                            activity.getQuantityString(hiddenTo.hiddenToResId(), 1),
                            anchor = activity.undoSnackbarAnchor(),
                        ) {
                            model.hideBaseNotes(longArrayOf(id), !hiddenTo)
                        }
                    } else if (data.hasExtra(EXTRA_NOTE_ID)) {
                        // If a note has been moved inside of EditActivity
                        // present snackbar to undo it
                        val id = data.getLongExtra(EXTRA_NOTE_ID, -1)
                        val folderFrom = Folder.valueOf(data.getStringExtra(EXTRA_FOLDER_FROM)!!)
                        val folderTo = Folder.valueOf(data.getStringExtra(EXTRA_FOLDER_TO)!!)
                        // The date the note has without the move: given back with its folder
                        val modifiedTimestamp =
                            if (data.hasExtra(EXTRA_MODIFIED_TIMESTAMP)) {
                                data.getLongExtra(EXTRA_MODIFIED_TIMESTAMP, 0L)
                            } else null
                        val activity = requireActivity()
                        activity.showUndoSnackbar(
                            activity.getQuantityString(folderTo.movedToResId(), 1),
                            anchor = activity.undoSnackbarAnchor(),
                        ) {
                            model.moveBaseNoteBack(id, folderFrom, folderTo, modifiedTimestamp)
                        }
                    }
                }
            }
    }

    /**
     * Goes back to the top of the list after a note has been edited, instead of where the list was
     * left. The edited note may still be about to move in the list (its new content not emitted
     * yet): the scroll is done again with the next list displayed shortly after.
     */
    private fun scrollToTopAfterEdit() {
        val listView = binding?.MainListView ?: return
        listView.scrollToPosition(0)
        if (isCurrentPage()) (activity as? MainActivity)?.onNotesJumped(atTop = true)
        scrollToTopPending = true
        listView.removeCallbacks(clearScrollToTopPending)
        listView.postDelayed(clearScrollToTopPending, RETURN_TRANSITION_MS)
    }

    /**
     * Follows the changes of the note opened from this list while it is hidden: the list is already
     * at its top when it appears again if the note has been changed, and back where it was if the
     * change has been undone.
     */
    private fun onEditedNoteChanged(changed: Boolean) {
        val listView = binding?.MainListView ?: return
        if (changed && positionBeforeEdit == null) {
            positionBeforeEdit = listView.firstVisiblePosition()
            listView.scrollToPosition(0)
            if (isCurrentPage()) (activity as? MainActivity)?.onNotesJumped(atTop = true)
        } else if (!changed) {
            val (position, offset) = positionBeforeEdit ?: return
            positionBeforeEdit = null
            when (val layoutManager = listView.layoutManager) {
                is LinearLayoutManager -> layoutManager.scrollToPositionWithOffset(position, offset)
                is StaggeredGridLayoutManager ->
                    layoutManager.scrollToPositionWithOffset(position, offset)
                else -> listView.scrollToPosition(position)
            }
            if (isCurrentPage()) {
                (activity as? MainActivity)?.onNotesJumped(atTop = position == 0 && offset == 0)
            }
        }
    }

    /** First visible position of the list and the offset of its top, in list or grid view. */
    private fun RecyclerView.firstVisiblePosition(): Pair<Int, Int> {
        val position =
            when (val layoutManager = layoutManager) {
                is LinearLayoutManager -> layoutManager.findFirstVisibleItemPosition()
                is StaggeredGridLayoutManager ->
                    layoutManager.findFirstVisibleItemPositions(null).minOrNull()
                else -> null
            } ?: RecyclerView.NO_POSITION
        if (position == RecyclerView.NO_POSITION) return 0 to 0
        return position to (layoutManager?.findViewByPosition(position)?.top ?: 0)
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
                        goToActivity(item.type.editor, item)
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
                    cardDate.dateFormat,
                    TimeFormat.NONE,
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
            // Before the adapter: the cards come from the pool shared by the screens of the notes
            if (!useReminderRows()) {
                (activity as? MainActivity)?.notesViewPool?.let { setRecycledViewPool(it) }
            }
            adapter = notesAdapter
            itemAnimator = SkippableItemAnimator(::areItemAnimationsEnabled)
            setHasFixedSize(false)
            HomeScrollLog.attachList(
                this,
                scrollLogName(),
                ::isCurrentPage,
            )
            addOnScrollListener(
                object : RecyclerView.OnScrollListener() {
                    override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                        if (!isCurrentPage()) return
                        (activity as? MainActivity)?.onNotesScrolled(
                            dy,
                            atTop = !recyclerView.canScrollVertically(-1),
                            dragged =
                                recyclerView.scrollState == RecyclerView.SCROLL_STATE_DRAGGING,
                        )
                    }

                    override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                        // Once the list is at rest: a release often flings it a little, the header
                        // with it, and the header snaps at the end of each nested scroll (touch,
                        // then fling), which would stop an animation of the header started before
                        if (newState != RecyclerView.SCROLL_STATE_IDLE || !isCurrentPage()) return
                        (activity as? MainActivity)?.onNotesScrollEnded(
                            atTop = !recyclerView.canScrollVertically(-1)
                        )
                    }
                }
            )
        }
    }

    /**
     * The discreet fast scroller of the editor: steady thumb and continuous drag, the height of the
     * list estimated from the cards seen (see [ListScrollHelper]). The estimates of the layout
     * managers, read by the scroller of RecyclerView, made the thumb jump back and forth with the
     * heights of the cards on screen. Only a touch on the thumb drags it.
     */
    private fun setupFastScroll() {
        val list = binding?.MainListView ?: return
        val context = requireContext()
        val metrics = ListScrollMetrics().apply { rows = scrollRows }
        list.addFastScroll(
            context,
            context.getArdoiseColor(ArdoiseColor.INK_SECONDARY),
            ListScrollHelper(list, metrics, grabsThumbOnly = true),
        )
    }

    /**
     * Identity of the rows of the list, by which a card keeps its height as it moves (a note edited
     * goes to the top), see [ListScrollMetrics]: the note, and its type for the estimate of the
     * cards not seen; the section headers span the columns of the grid.
     */
    private val scrollRows =
        object : ListScrollMetrics.Rows {
            private fun itemAt(position: Int): Item? =
                notesAdapter?.takeIf { position < it.itemCount }?.getItem(position)

            override fun keyOf(position: Int): Long =
                when (val item = itemAt(position)) {
                    is BaseNote ->
                        ListScrollMetrics.key(
                            if (useReminderRows()) ROW_REMINDER
                            else
                                when (item.type) {
                                    Type.NOTE -> ROW_NOTE
                                    Type.LIST -> ROW_LIST
                                    Type.DOCUMENT -> ROW_DOCUMENT
                                },
                            item.id,
                        )
                    is Header ->
                        ListScrollMetrics.key(
                            ROW_HEADER,
                            item.section?.ordinal ?: item.label.hashCode(),
                        )
                    null -> ListScrollMetrics.key(ROW_HEADER, position)
                }

            override fun isFullSpan(position: Int) =
                useReminderRows() || itemAt(position) !is BaseNote
        }

    protected open fun notesAdapterSortCallback():
        (BaseNoteAdapter) -> SortedListAdapterCallback<Item> = { adapter ->
        model.preferences.notesSorting.value.createCallback(adapter)
    }

    private fun setupObserver() {
        var lastSubmittedList: List<Item>? = null
        var isShown = false
        var currentAppliedSort = model.preferences.notesSorting.value

        // Collected while hidden too, so that the notes edited in another screen are already up to
        // date when going back
        viewLifecycleOwner.repeatOnLifecycleScope(Lifecycle.State.CREATED) {
            getFlow().collect { list ->
                // The view of a screen being left keeps its content during the transition
                if (isLeaving()) return@collect
                if (list != lastSubmittedList) {
                    if (lastSubmittedList == null) {
                        Probe.log(
                            "${this@NotesFragment::class.simpleName}" +
                                "${if (showsHiddenNotes) " (hidden)" else ""}: " +
                                "first list, ${list.size} items"
                        )
                    }
                    lastSubmittedList = list
                    Probe.time("  submitList") { notesAdapter?.submitList(list) }
                    if (scrollToTopPending) {
                        scrollToTopPending = false
                        binding?.MainListView?.scrollToPosition(0)
                    }
                }
                binding?.EmptyState?.isVisible = list.isEmpty()
                onListSubmitted()
                if (!isShown && isReadyToBeShown(list)) {
                    isShown = true
                    startPostponedEnterTransition()
                }
            }
        }
        viewLifecycleOwner.repeatOnLifecycleScope(Lifecycle.State.CREATED) {
            EditActivity.isNoteChanged.collect { changed ->
                if (isEditingNote) onEditedNoteChanged(changed)
            }
        }
        viewLifecycleOwner.repeatOnLifecycleScope {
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
                val isGrid = listView.layoutManager is StableStaggeredGridLayoutManager
                if (isGrid != (notesView == NotesView.GRID)) {
                    listView.layoutManager = createLayoutManager(notesView)
                    // The views recycled from the previous layout manager keep layout params
                    // that the grid converts without their full span: the section headers would
                    // then fill a single column, mixing the pinned notes with the others.
                    listView.recycledViewPool.clear()
                }
            }
        }
    }

    private fun createLayoutManager(notesView: NotesView): RecyclerView.LayoutManager =
        if (notesView == NotesView.GRID) {
            StableStaggeredGridLayoutManager(2)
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
        EditActivity.isNoteChanged.value = false
        isEditingNote = true
        positionBeforeEdit = null
        openNoteActivityResultLauncher.launch(intent)
    }

    abstract fun getBackground(): Int

    /** Title of the empty state, displayed when there is no note. */
    abstract fun getEmptyTitle(): String

    /** Name of this list in the logs of the scroll of the home screen ([HomeScrollLog]). */
    protected open fun scrollLogName(): String = this::class.simpleName ?: "list"

    /** Optional explanation displayed below [getEmptyTitle]. */
    open fun getEmptyMessage(): String? = null

    /** Whether this screen, or the one containing it (a page of the overview), is being left. */
    private fun isLeaving(): Boolean =
        generateSequence(this as Fragment) { it.parentFragment }.any { it.isRemoving }

    /**
     * Whether this list is the one displayed: the scroll of a page of the overview hidden on the
     * side (a list relaid out while hidden) does not fold or unfold the header.
     */
    protected open fun isCurrentPage() = true

    /** Whether the list should scroll to newly inserted items (e.g. a newly created note). */
    protected open fun shouldScrollToInsertedItems() = true

    /**
     * Whether [list], emitted by [getFlow], is the content to display when the screen appears (see
     * [postponeEnterTransition]). Otherwise the screen appears after a short timeout.
     */
    protected open fun isReadyToBeShown(list: List<Item>) = true

    /**
     * Whether the screen waits for its notes before appearing (see [isReadyToBeShown]). A screen
     * whose header changes with it (a secondary screen) appears at once, in step with the header.
     */
    protected open fun postponesEnter() = true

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
        private const val ENTER_POSTPONE_TIMEOUT_MS = 300L
        private const val RETURN_TRANSITION_MS = 500L

        /** Kinds of the rows of the list, see [scrollRows]. */
        private const val ROW_HEADER = 0
        private const val ROW_NOTE = 1
        private const val ROW_LIST = 2
        private const val ROW_DOCUMENT = 3
        private const val ROW_REMINDER = 4
    }
}

/** Updates the empty state (icon, title and optional message) of the notes list. */
internal fun FragmentNotesBinding.setEmptyState(iconResId: Int, title: String, message: String?) {
    ImageView.setImageResource(iconResId)
    EmptyTitle.text = title
    EmptyMessage.text = message
    EmptyMessage.isVisible = !message.isNullOrEmpty()
}
