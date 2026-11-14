package com.klaver.notes.presentation.activity.note

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.WindowInsets
import androidx.core.view.doOnNextLayout
import androidx.core.view.doOnPreDraw
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SortedList
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.alertDialogBuilder
import com.klaver.notes.presentation.doOnWindowFocus
import com.klaver.notes.presentation.getColorFromAttr
import com.klaver.notes.presentation.getContrastFontColor
import com.klaver.notes.presentation.getQuantityString
import com.klaver.notes.presentation.setCancelButton
import com.klaver.notes.presentation.setCompoundDrawableTint
import com.klaver.notes.presentation.setOnNextAction
import com.klaver.notes.presentation.showKeyboardOnFocusedItem
import com.klaver.notes.presentation.view.note.action.MoreListBottomSheet
import com.klaver.notes.presentation.view.note.listitem.HighlightText
import com.klaver.notes.presentation.view.note.listitem.ListItemDragCallback
import com.klaver.notes.presentation.view.note.listitem.ListManager
import com.klaver.notes.presentation.view.note.listitem.adapter.CheckedListItemAdapter
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemAdapter
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemHighlight
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemVH
import com.klaver.notes.presentation.view.note.listitem.init
import com.klaver.notes.presentation.view.note.listitem.setItems
import com.klaver.notes.presentation.view.note.listitem.sorting.SortedItemsList
import com.klaver.notes.presentation.view.note.listitem.splitByChecked
import com.klaver.notes.presentation.view.note.listitem.toMutableList
import com.klaver.notes.presentation.viewmodel.preference.EditListAction
import com.klaver.notes.presentation.viewmodel.preference.autoSortByCheckedEnabled
import com.klaver.notes.presentation.viewmodel.preference.callback
import com.klaver.notes.presentation.withAlpha
import com.klaver.notes.utils.findAllOccurrences
import com.klaver.notes.utils.indices
import com.klaver.notes.utils.mapIndexedSuspended
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class EditListActivity : EditActivity(Type.LIST) {

    private var adapter: ListItemAdapter? = null
    private var adapterChecked: CheckedListItemAdapter? = null
    private val items: MutableList<ListItem>
        get() = adapter!!.items

    private var itemsChecked: SortedItemsList? = null
    private lateinit var listManager: ListManager
    private val listActionHandler: NoteListActionHandler by lazy {
        NoteListActionHandler(listManager, ::confirmDeleteCheckedItems)
    }

    override fun finish() {
        noteModel.setItems(items.toMutableList() + (itemsChecked?.toMutableList() ?: listOf()))
        super.finish()
    }

    override fun updateModel() {
        super.updateModel()
        if (crashing) {
            // Without a safe list, the note keeps the items it was loaded or last saved with
            listManager.itemsToSaveOnCrash()?.let { noteModel.setItems(it) }
            return
        }
        noteModel.setItems(items.toMutableList() + (itemsChecked?.toMutableList() ?: listOf()))
    }

    override fun describeOnCrash() = listManager.describeStructure()

    override fun onSaveInstanceState(outState: Bundle) {
        updateModel()
        binding.MainListView.focusedChild?.let { focusedChild ->
            val viewHolder = binding.MainListView.findContainingViewHolder(focusedChild)
            if (viewHolder is ListItemVH) {
                val itemPos = binding.MainListView.getChildAdapterPosition(focusedChild)
                if (itemPos > -1) {
                    val (selectionStart, selectionEnd) = viewHolder.getSelection()
                    outState.apply {
                        putInt(EXTRA_ITEM_POS, itemPos)
                        putInt(EXTRA_SELECTION_START, selectionStart)
                        putInt(EXTRA_SELECTION_END, selectionEnd)
                    }
                }
            }
        }

        outState.putBoolean(EXTRA_CHECKED_EXPANDED, checkedExpanded)
        super.onSaveInstanceState(outState)
    }

    override fun openMoreOptionsBottomSheet() {
        MoreListBottomSheet(
                noteModel,
                actionHandler,
                listActionHandler,
                hasCheckedSection = adapterChecked != null,
            )
            .show(supportFragmentManager, MoreListBottomSheet.TAG)
    }

    /** Amount of checked items, in the list and in the checked section. */
    private val checkedItemsCount: Int
        get() = (adapter?.items?.count { it.checked } ?: 0) + (itemsChecked?.size() ?: 0)

    private fun confirmDeleteCheckedItems(onConfirm: () -> Unit) {
        val count = checkedItemsCount
        if (count == 0) return
        this.alertDialogBuilder()
            .setTitle(getQuantityString(R.plurals.delete_checked_items_title, count))
            .setMessage(R.string.delete_checked_items_message)
            .setCancelButton()
            .setPositiveButton(CommonsR.string.delete) { _, _ -> onConfirm() }
            .show()
    }

    private suspend fun SortedList<ListItem>.highlightSearch(
        search: String,
        adapter: HighlightText?,
        resultPosCounter: AtomicInteger,
        alreadyNotifiedItemPos: MutableSet<Int>,
    ): Int {
        return mapIndexedSuspended { idx, item ->
            val occurrences =
                withContext(Dispatchers.Default) { item.body.findAllOccurrences(search) }
            occurrences.onEach { (startIdx, endIdx) ->
                adapter?.highlightText(
                    ListItemHighlight(
                        idx,
                        resultPosCounter.getAndIncrement(),
                        startIdx,
                        endIdx,
                        false,
                    )
                )
            }
            if (occurrences.isNotEmpty()) {
                alreadyNotifiedItemPos.add(idx)
            }
            occurrences.size
        }
            .sum()
    }

    private suspend fun List<ListItem>.highlightSearch(
        search: String,
        adapter: ListItemAdapter?,
        resultPosCounter: AtomicInteger,
        alreadyNotifiedItemPos: MutableSet<Int>,
    ): Int {
        return mapIndexedSuspended { idx, item ->
            val occurrences =
                withContext(Dispatchers.Default) { item.body.findAllOccurrences(search) }
            occurrences.onEach { (startIdx, endIdx) ->
                adapter?.highlightText(
                    ListItemHighlight(
                        idx,
                        resultPosCounter.getAndIncrement(),
                        startIdx,
                        endIdx,
                        false,
                    )
                )
            }
            if (occurrences.isNotEmpty()) {
                alreadyNotifiedItemPos.add(idx)
            }
            occurrences.size
        }
            .sum()
    }

    override suspend fun highlightSearchResults(search: String): Int {
        val resultPosCounter = AtomicInteger(0)
        val alreadyNotifiedItemPos = mutableSetOf<Int>()
        adapter?.clearHighlights()
        adapterChecked?.clearHighlights()
        val amount =
            items.highlightSearch(search, adapter, resultPosCounter, alreadyNotifiedItemPos) +
                (itemsChecked?.highlightSearch(
                    search,
                    adapterChecked,
                    resultPosCounter,
                    alreadyNotifiedItemPos,
                ) ?: 0)
        items.indices
            .filter { !alreadyNotifiedItemPos.contains(it) }
            .forEach { adapter?.notifyItemChanged(it) }
        itemsChecked
            ?.indices
            ?.filter { !alreadyNotifiedItemPos.contains(it) }
            ?.forEach { adapter?.notifyItemChanged(it) }
        return amount
    }

    override fun selectSearchResult(resultPos: Int) {
        var selectedItemPos = adapter!!.selectHighlight(resultPos)
        if (selectedItemPos == -1 && adapterChecked != null) {
            selectedItemPos = adapterChecked!!.selectHighlight(resultPos)
            if (selectedItemPos != -1) {
                if (!checkedExpanded) setCheckedSectionExpanded(true)
                // Under a folded task: unfolded, then laid out
                if (adapterChecked!!.reveal(selectedItemPos)) {
                    binding.CheckedListView.doOnNextLayout {
                        binding.CheckedListView.scrollToItemPosition(selectedItemPos)
                    }
                } else {
                    binding.CheckedListView.scrollToItemPosition(selectedItemPos)
                }
            }
        } else if (selectedItemPos != -1) {
            // Under a folded task or among folded checked subtasks: unfolded, then laid out
            if (adapter!!.reveal(selectedItemPos)) {
                binding.MainListView.doOnNextLayout {
                    binding.MainListView.scrollToItemPosition(selectedItemPos)
                }
            } else {
                binding.MainListView.scrollToItemPosition(selectedItemPos)
            }
        }
    }

    private fun RecyclerView.scrollToItemPosition(position: Int) {
        val scroll = Runnable {
            findViewHolderForAdapterPosition(position)?.itemView?.let {
                binding.ScrollView.scrollTo(0, top + it.top)
            }
        }
        // The item can be beyond the first screen, not laid out yet
        if (removeFirstScreenLimits()) doOnNextLayout { post(scroll) } else post(scroll)
    }

    /**
     * A long list is displayed with only the items of the first screen, without waiting for all of
     * them to be created: the others are laid out once it is drawn.
     */
    private fun limitListsToFirstScreen() {
        // Height of the window between the toolbar and the bottom bar, evaluated when the lists are
        // measured: the note can be loaded before the first layout of the window (the toolbar is
        // measured before the scroll view, the bottom bar maybe not yet)
        val visibleHeight = {
            val window = windowManager.currentWindowMetrics
            val bars = window.windowInsets.getInsets(WindowInsets.Type.systemBars())
            window.bounds.height() -
                bars.top -
                maxOf(bars.bottom, binding.BottomAppBarLayout.measuredHeight) -
                binding.Toolbar.measuredHeight -
                binding.ToolbarDivider.measuredHeight
        }
        binding.MainListView.limitToFirstScreen(visibleHeight)
        binding.CheckedListView.limitToFirstScreen(visibleHeight)
        binding.MainListView.doOnPreDraw { binding.MainListView.post { removeFirstScreenLimits() } }
    }

    /** Whether the lists were limited to their first screen. */
    private fun removeFirstScreenLimits(): Boolean {
        val main = binding.MainListView.removeFirstScreenLimit()
        val checked = binding.CheckedListView.removeFirstScreenLimit()
        return main || checked
    }

    override fun configureUI() {
        binding.EnterTitle.setOnNextAction { listManager.moveFocusToNext(-1) }

        if (noteModel.items.isEmpty()) {
            listManager.add(pushChange = false)
        }
        // Existing lists open without the keyboard (checking items never opens it), new ones are
        // ready to be written
        if (noteModel.isNewNote) {
            binding.MainListView.doOnWindowFocus {
                binding.MainListView.showKeyboardOnFocusedItem()
            }
        }
    }

    override fun setupListeners() {
        super.setupListeners()
        binding.AddItem.setOnClickListener { listManager.addTask() }
        binding.CheckedHeader.setOnClickListener { setCheckedSectionExpanded(!checkedExpanded) }
        // Only 2 actions: visible buttons rather than a menu
        binding.CheckedUncheckAll.setOnClickListener {
            listActionHandler.handleAction(EditListAction.UNCHECK_ALL)
        }
        binding.CheckedDelete.setOnClickListener {
            listActionHandler.handleAction(EditListAction.DELETE_CHECKED)
        }
    }

    /** Whether the section of the checked items is expanded, remembered per note. */
    private var checkedExpanded = false

    private fun setCheckedSectionExpanded(expanded: Boolean) {
        checkedExpanded = expanded
        if (expanded) expandedCheckedSections.add(noteModel.id)
        else expandedCheckedSections.remove(noteModel.id)
        updateCheckedSection()
    }

    private fun updateCheckedSection() {
        val checkedCount = itemsChecked?.size() ?: 0
        val showSection = adapterChecked != null && checkedCount > 0
        binding.CheckedHeader.isVisible = showSection
        binding.CheckedActions.isVisible = showSection && checkedExpanded
        binding.CheckedListView.isVisible = showSection && checkedExpanded
        if (showSection) {
            binding.CheckedHeaderText.text =
                getQuantityString(R.plurals.checked_items_count, checkedCount)
            binding.CheckedHeaderChevron.rotation = if (checkedExpanded) 90f else 0f
            binding.CheckedHeader.contentDescription =
                "${binding.CheckedHeaderText.text}, ${
                    getString(if (checkedExpanded) R.string.expanded else R.string.collapsed)
                }"
        }
    }

    /** Progress of the checked items, displayed below the title. */
    private fun updateListProgress() {
        val uncheckedList = adapter?.items ?: return
        val checkedInChecked = itemsChecked?.size() ?: 0
        val total = uncheckedList.size + checkedInChecked
        val checked = uncheckedList.count { it.checked } + checkedInChecked
        binding.ListProgressLayout.isVisible = total > 0
        binding.ListProgress.apply {
            max = total.coerceAtLeast(1)
            setProgressCompat(checked, false)
        }
        binding.ListProgressText.text = getString(R.string.list_progress, checked, total)
        binding.ListProgressText.contentDescription =
            getString(R.string.checked_items_progress, checked, total)
        // Same progress in the top bar, once the content's one has scrolled out of view
        binding.CompactProgress.apply {
            max = total.coerceAtLeast(1)
            setProgressCompat(checked, false)
        }
        binding.CompactProgressText.text = "$checked/$total"
        binding.CompactProgressText.contentDescription = binding.ListProgressText.contentDescription
        updateCheckedSection()
        updateCompactHeader()
    }

    private val listChangesObserver =
        object : RecyclerView.AdapterDataObserver() {
            override fun onChanged() = postUpdate()

            override fun onItemRangeChanged(positionStart: Int, itemCount: Int) = postUpdate()

            override fun onItemRangeChanged(positionStart: Int, itemCount: Int, payload: Any?) =
                postUpdate()

            override fun onItemRangeInserted(positionStart: Int, itemCount: Int) = postUpdate()

            override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) = postUpdate()

            override fun onItemRangeMoved(fromPosition: Int, toPosition: Int, itemCount: Int) =
                postUpdate()

            private fun postUpdate() {
                binding.ListProgressLayout.removeCallbacks(updateListProgressRunnable)
                binding.ListProgressLayout.post(updateListProgressRunnable)
            }
        }

    private val updateListProgressRunnable = Runnable { updateListProgress() }

    override fun setStateFromModel(savedInstanceState: Bundle?) {
        super.setStateFromModel(savedInstanceState)
        // Lifted item while dragged: shadow-float
        val elevation = resources.getDimension(CommonsR.dimen.ardoise_elevation_float)
        listManager =
            ListManager(
                binding.MainListView,
                changeHistory,
                preferences,
                inputMethodManager,
                {
                    if (isInSearchMode()) {
                        endSearch()
                    }
                },
                { _ ->
                    if (isInSearchMode() && search.results.value > 0) {
                        updateSearchResults(search.query)
                    }
                },
                { items -> updateJumpButtonsVisibility(items) },
            )
        // "Add item" fades out while an item is dragged: it isn't a place to drop it
        listManager.onDragStateChanged = { dragging ->
            binding.AddItem.isEnabled = !dragging
            binding.AddItem.animate()
                .alpha(if (dragging) 0f else 1f)
                .setDuration(ListItemDragCallback.FOLD_DURATION)
                .start()
        }
        adapter =
            ListItemAdapter(
                colorInt,
                noteModel.textSize,
                elevation,
                preferences,
                listManager,
                false,
                binding.ScrollView,
            )
        val initializedItems = noteModel.items.init(true)
        if (preferences.autoSortByCheckedEnabled) {
            val (checkedItems, uncheckedItems) = initializedItems.splitByChecked()
            adapter?.submitList(uncheckedItems.toMutableList())
            adapterChecked =
                CheckedListItemAdapter(
                    colorInt,
                    noteModel.textSize,
                    elevation,
                    preferences,
                    listManager,
                    true,
                    binding.ScrollView,
                )
            itemsChecked =
                SortedItemsList(preferences.listItemSorting.value.callback(adapterChecked!!))
                    .apply { setItems(checkedItems.toMutableList()) }
            adapterChecked?.setList(itemsChecked!!)
            binding.CheckedListView.adapter = adapterChecked
        } else {
            adapter?.submitList(initializedItems.toMutableList())
        }
        listManager.init(adapter!!, itemsChecked, adapterChecked)
        // Recreated: the focused item to restore can be anywhere in the list
        if (savedInstanceState == null) limitListsToFirstScreen()
        binding.MainListView.adapter = adapter
        adapter?.registerAdapterDataObserver(listChangesObserver)
        adapterChecked?.registerAdapterDataObserver(listChangesObserver)
        checkedExpanded =
            savedInstanceState?.getBoolean(EXTRA_CHECKED_EXPANDED)
                ?: expandedCheckedSections.contains(noteModel.id)
        updateListProgress()

        savedInstanceState?.let {
            val itemPos = it.getInt(EXTRA_ITEM_POS, -1)
            if (itemPos > -1) {
                binding.MainListView.apply {
                    post {
                        scrollToPosition(itemPos)
                        val viewHolder = findViewHolderForLayoutPosition(itemPos)
                        if (viewHolder is ListItemVH) {
                            val selectionStart = it.getInt(EXTRA_SELECTION_START, -1)
                            val selectionEnd = it.getInt(EXTRA_SELECTION_END, -1)
                            viewHolder.focusEditText(
                                selectionStart,
                                selectionEnd,
                                inputMethodManager,
                            )
                        }
                    }
                }
            }
        }
    }

    /** The items of a version received from another device, merged: see [showStoredChange]. */
    override fun showMerged(shown: BaseNote, merged: BaseNote) {
        super.showMerged(shown, merged)
        if (merged.items != shown.items && adapter != null) {
            listManager.load(noteModel.items)
            updateListProgress()
        }
    }

    override fun setColor() {
        super.setColor()
        adapter?.setBackgroundColor(colorInt)
        adapterChecked?.setBackgroundColor(colorInt)
        val controlsColor = getContrastFontColor(colorInt)
        val isDefaultColor = noteModel.color == BaseNote.COLOR_DEFAULT
        // "Add item" and the progress use the primary color on notes without color
        val accentColor =
            if (isDefaultColor) getColorFromAttr(androidx.appcompat.R.attr.colorPrimary)
            else controlsColor
        binding.AddItem.apply {
            setTextColor(accentColor)
            setCompoundDrawableTint(accentColor)
        }
        binding.ListProgress.setListProgressColors(colorInt)
        binding.ListProgressText.setTextColor(controlsColor.withAlpha(0.72f))
        binding.CheckedHeaderChevron.imageTintList =
            ColorStateList.valueOf(controlsColor.withAlpha(0.72f))
        binding.CheckedHeaderText.setTextColor(controlsColor.withAlpha(0.72f))
        binding.CheckedUncheckAll.setTextColor(accentColor)
        binding.CheckedDelete.setTextColor(
            if (isDefaultColor) getColorFromAttr(androidx.appcompat.R.attr.colorError)
            else controlsColor
        )
    }

    companion object {
        private const val EXTRA_ITEM_POS = "notallyx.intent.extra.ITEM_POS"
        private const val EXTRA_SELECTION_START = "notallyx.intent.extra.EXTRA_SELECTION_START"
        private const val EXTRA_SELECTION_END = "notallyx.intent.extra.EXTRA_SELECTION_END"
        private const val EXTRA_CHECKED_EXPANDED = "notallyx.intent.extra.CHECKED_EXPANDED"

        /** Notes whose checked items section has been expanded (collapsed by default). */
        private val expandedCheckedSections = mutableSetOf<Long>()
    }
}
