package com.klaver.notes.presentation.activity.note

import android.content.res.ColorStateList
import android.graphics.Rect
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import androidx.core.view.doOnPreDraw
import androidx.core.view.isVisible
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.EditorLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SimpleItemAnimator
import androidx.recyclerview.widget.SortedList
import com.google.android.material.snackbar.Snackbar
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.addFastScroll
import com.klaver.notes.presentation.alertDialogBuilder
import com.klaver.notes.presentation.doOnWindowFocus
import com.klaver.notes.presentation.getColorFromAttr
import com.klaver.notes.presentation.getContrastFontColor
import com.klaver.notes.presentation.getQuantityString
import com.klaver.notes.presentation.setCancelButton
import com.klaver.notes.presentation.setCompoundDrawableTint
import com.klaver.notes.presentation.setOnNextAction
import com.klaver.notes.presentation.showKeyboardOnFocusedItem
import com.klaver.notes.presentation.view.misc.ListScrollHelper
import com.klaver.notes.presentation.view.misc.ListScrollMetrics
import com.klaver.notes.presentation.view.misc.ViewRowAdapter
import com.klaver.notes.presentation.view.note.action.MoreListBottomSheet
import com.klaver.notes.presentation.view.note.listitem.HighlightText
import com.klaver.notes.presentation.view.note.listitem.ListItemDragCallback
import com.klaver.notes.presentation.view.note.listitem.ListManager
import com.klaver.notes.presentation.view.note.listitem.adapter.CheckedListItemAdapter
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemAdapter
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemHighlight
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemVH
import com.klaver.notes.presentation.view.note.listitem.init
import com.klaver.notes.presentation.view.note.listitem.positionInList
import com.klaver.notes.presentation.view.note.listitem.setItems
import com.klaver.notes.presentation.view.note.listitem.sorting.SortedItemsList
import com.klaver.notes.presentation.view.note.listitem.splitByChecked
import com.klaver.notes.presentation.view.note.listitem.toMutableList
import com.klaver.notes.presentation.viewmodel.preference.EditListAction
import com.klaver.notes.presentation.viewmodel.preference.autoSortByCheckedEnabled
import com.klaver.notes.presentation.viewmodel.preference.callback
import com.klaver.notes.presentation.withAlpha
import com.klaver.notes.utils.Probe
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
    internal val listActionHandler: NoteListActionHandler by lazy {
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
        listManager.focusedRow()?.let { viewHolder ->
            val itemPos = viewHolder.bindingAdapterPosition
            if (itemPos > -1) {
                val (selectionStart, selectionEnd) = viewHolder.getSelection()
                outState.apply {
                    putInt(EXTRA_ITEM_POS, itemPos)
                    putInt(EXTRA_SELECTION_START, selectionStart)
                    putInt(EXTRA_SELECTION_END, selectionEnd)
                }
            }
        }

        outState.putBoolean(EXTRA_CHECKED_EXPANDED, checkedExpanded)
        super.onSaveInstanceState(outState)
    }

    override fun openMoreOptionsBottomSheet() {
        MoreListBottomSheet().show(supportFragmentManager, MoreListBottomSheet.TAG)
    }

    /**
     * Whether the checked items have their own section, with "Uncheck all" and "Delete checked":
     * also before the list is shown (recreated editor), from the setting [configureUI] follows.
     */
    internal val hasCheckedSection: Boolean
        get() = adapterChecked != null || (adapter == null && preferences.autoSortByCheckedEnabled)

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
                // Under a folded task: unfolded, laid out as the list scrolls to it
                adapterChecked!!.reveal(selectedItemPos)
                scrollToItem(adapterChecked!!, selectedItemPos)
            }
        } else if (selectedItemPos != -1) {
            // Under a folded task or among folded checked subtasks: unfolded, laid out as the list
            // scrolls to it
            adapter!!.reveal(selectedItemPos)
            scrollToItem(adapter!!, selectedItemPos)
        }
    }

    /**
     * Scrolls the list so that the item at [position] of [itemsAdapter] (the items, or the checked
     * items) is at the top of the screen, as close as the list can.
     */
    private fun scrollToItem(itemsAdapter: RecyclerView.Adapter<*>, position: Int) {
        val list = binding.MainListView
        val inList = list.positionInList(itemsAdapter, position)
        if (inList == RecyclerView.NO_POSITION) return
        (list.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(inList, 0)
    }

    /**
     * The parts of the note around the items, each shown as a row of the list: the list scrolls the
     * whole note, and only creates and lays out the rows on screen (the items of a long list were
     * all laid out in the scroll view of the note, at each change).
     */
    private val headerRow by lazy { ViewRowAdapter(binding.NoteHeader) }
    private val footerRow by lazy { ViewRowAdapter(binding.ListFooter) }
    private val audioRow by lazy { ViewRowAdapter(binding.AudioLayout) }

    /**
     * The rows of the list, in order: the header of the note, the items, "Add item" and the header
     * of the checked section, the checked items while the section is expanded, the recordings.
     */
    private var rows: ConcatAdapter? = null

    override val contentScroller: View
        get() = binding.MainListView

    override val contentParts: List<View>
        get() = listOf(binding.NoteHeader, binding.ListFooter, binding.AudioLayout)

    override fun noteHeaderTop(): Int? {
        val list = binding.MainListView
        if (list.childCount == 0) return null
        val header = binding.NoteHeader
        // Its row is let go of once scrolled away: above the screen
        return if (header.parent === list) header.top else Int.MIN_VALUE / 2
    }

    /** Whether the row at [position] of the list is an item folded away, see [rows]. */
    private fun isHiddenRow(position: Int): Boolean {
        val rows = rows ?: return false
        if (position < 0 || position >= rows.itemCount) return false
        val part = rows.getWrappedAdapterAndPosition(position)
        return when {
            part.first === adapter -> adapter!!.isHidden(part.second)
            part.first === adapterChecked -> adapterChecked!!.isHidden(part.second)
            else -> false
        }
    }

    /**
     * Identity of the row at [position] of the list, by which it keeps its height as it moves (an
     * item checked, folded, dragged...), see [ListScrollMetrics]: its kind, and the id of its item.
     */
    private fun rowKey(position: Int): Long {
        val rows = rows ?: return ListScrollMetrics.key(ROW_HEADER, position)
        if (position < 0 || position >= rows.itemCount) {
            return ListScrollMetrics.key(ROW_HEADER, position)
        }
        val part = rows.getWrappedAdapterAndPosition(position)
        return when {
            part.first === adapter ->
                ListScrollMetrics.key(ROW_ITEM, adapter!!.currentList[part.second].id)
            part.first === adapterChecked ->
                ListScrollMetrics.key(ROW_CHECKED_ITEM, itemsChecked!![part.second].id)
            part.first === footerRow -> ListScrollMetrics.key(ROW_FOOTER, 0)
            part.first === audioRow -> ListScrollMetrics.key(ROW_AUDIO, 0)
            else -> ListScrollMetrics.key(ROW_HEADER, 0)
        }
    }

    /** Shows the items, the parts of the note around them, see [rows]. */
    private fun showRows() {
        val list = binding.MainListView
        rows =
            ConcatAdapter(listOfNotNull(headerRow, adapter, footerRow, audioRow)).also {
                list.adapter = it
            }
        (list.layoutManager as EditorLayoutManager).apply {
            setHidden { isHiddenRow(it) }
            setRows { rowKey(it) }
        }
        if (
            (0 until list.itemDecorationCount).none {
                list.getItemDecorationAt(it) === rowsDecoration
            }
        ) {
            list.addItemDecoration(rowsDecoration)
        }
    }

    /**
     * Shows or hides the rows of the checked items (section expanded or not). At once, as the
     * header of the section changes: the rows don't fade in or out.
     */
    private fun showCheckedRows(show: Boolean) {
        val rows = rows ?: return
        val checked = adapterChecked ?: return
        if (show == rows.adapters.any { it === checked }) return
        val list = binding.MainListView
        val animator = list.itemAnimator
        list.itemAnimator = null
        if (show) rows.addAdapter(rows.adapters.indexOf(footerRow) + 1, checked)
        else rows.removeAdapter(checked)
        // The room above them
        list.invalidateItemDecorations()
        if (animator != null)
            list.doOnPreDraw { if (list.itemAnimator == null) list.itemAnimator = animator }
    }

    /** Whether the list shows the rows of the checked items. */
    private val checkedRowsShown: Boolean
        get() = adapterChecked?.let { checked -> rows?.adapters?.any { it === checked } } == true

    /**
     * The room around the rows, as the scroll view of a note has it: margins of the items, room
     * above the items and above the checked items, room at the end of the note (it doesn't end
     * against the bottom bar). With the room added by a drag around the items, see
     * [ListItemDragCallback.roomAbove].
     */
    private val rowsDecoration =
        object : RecyclerView.ItemDecoration() {
            private val itemStart by lazy {
                resources.getDimensionPixelSize(CommonsR.dimen.ardoise_space_2)
            }
            private val itemEnd by lazy {
                resources.getDimensionPixelSize(CommonsR.dimen.ardoise_space_1)
            }
            private val itemsTop by lazy {
                resources.getDimensionPixelSize(CommonsR.dimen.ardoise_space_1)
            }
            private val noteEnd by lazy {
                val value = TypedValue()
                theme.resolveAttribute(androidx.appcompat.R.attr.actionBarSize, value, true)
                TypedValue.complexToDimensionPixelSize(value.data, resources.displayMetrics)
            }

            override fun getItemOffsets(
                outRect: Rect,
                view: View,
                parent: RecyclerView,
                state: RecyclerView.State,
            ) {
                val holder = parent.getChildViewHolder(view)
                val drag = adapter?.dragCallback
                when {
                    holder is ListItemVH -> {
                        val rtl = parent.layoutDirection == View.LAYOUT_DIRECTION_RTL
                        outRect.set(
                            if (rtl) itemEnd else itemStart,
                            0,
                            if (rtl) itemStart else itemEnd,
                            0,
                        )
                    }
                    holder.bindingAdapter === headerRow ->
                        outRect.set(0, 0, 0, itemsTop + (drag?.roomAbove ?: 0))
                    holder.bindingAdapter === footerRow ->
                        outRect.set(
                            0,
                            drag?.roomBelow ?: 0,
                            0,
                            if (checkedRowsShown) itemsTop else 0,
                        )
                    holder.bindingAdapter === audioRow -> outRect.set(0, 0, 0, noteEnd)
                    else -> outRect.setEmpty()
                }
            }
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
        binding.AddItem.setOnClickListener {
            Probe.log("UI: add item")
            listManager.addTask()
        }
        binding.CheckedHeader.setOnClickListener {
            Probe.log("UI: checked section ${if (checkedExpanded) "collapsed" else "expanded"}")
            setCheckedSectionExpanded(!checkedExpanded)
        }
        // Only 2 actions: visible buttons rather than a menu
        binding.CheckedUncheckAll.setOnClickListener {
            Probe.log("UI: uncheck all")
            listActionHandler.handleAction(EditListAction.UNCHECK_ALL)
        }
        binding.CheckedDelete.setOnClickListener {
            Probe.log("UI: delete checked")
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
        showCheckedRows(showSection && checkedExpanded)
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
        // The first item checked on this device: how to mark an item in progress, once
        listManager.onItemChecked = {
            if (!preferences.listInProgressHintShown.value) {
                preferences.listInProgressHintShown.save(true)
                Snackbar.make(
                        binding.root,
                        R.string.list_item_in_progress_hint,
                        Snackbar.LENGTH_LONG,
                    )
                    .show()
            }
        }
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
                )
            itemsChecked =
                SortedItemsList(preferences.listItemSorting.value.callback(adapterChecked!!))
                    .apply { setItems(checkedItems.toMutableList()) }
            adapterChecked?.setList(itemsChecked!!)
        } else {
            adapter?.submitList(initializedItems.toMutableList())
        }
        listManager.init(adapter!!, itemsChecked, adapterChecked)
        showRows()
        adapter?.registerAdapterDataObserver(listChangesObserver)
        adapterChecked?.registerAdapterDataObserver(listChangesObserver)
        // Debug builds: what the lists are told, and when their animations end (NotesProbe)
        adapter?.registerAdapterDataObserver(Probe.adapterObserver("list"))
        adapterChecked?.registerAdapterDataObserver(Probe.adapterObserver("checked list"))
        // An item changed in place, without the cross-fade of a copy of its row: that animation
        // laid out the list once more at each change
        (binding.MainListView.itemAnimator as? SimpleItemAnimator)?.supportsChangeAnimations = false
        checkedExpanded =
            savedInstanceState?.getBoolean(EXTRA_CHECKED_EXPANDED)
                ?: expandedCheckedSections.contains(noteModel.id)
        updateListProgress()

        savedInstanceState?.let {
            val itemPos = it.getInt(EXTRA_ITEM_POS, -1)
            if (itemPos > -1) {
                binding.MainListView.post {
                    // The list scrolled to it first if it isn't laid out
                    listManager.withRow(itemPos) { viewHolder ->
                        val selectionStart = it.getInt(EXTRA_SELECTION_START, -1)
                        val selectionEnd = it.getInt(EXTRA_SELECTION_END, -1)
                        viewHolder.focusEditText(selectionStart, selectionEnd, inputMethodManager)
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

    /** How the fast scroller follows and scrolls the list, see [ListScrollHelper]. */
    internal val scrollHelper by lazy {
        ListScrollHelper(
            binding.MainListView,
            (binding.MainListView.layoutManager as EditorLayoutManager).scrollMetrics,
        )
    }

    override fun setColor() {
        super.setColor()
        adapter?.setBackgroundColor(colorInt)
        adapterChecked?.setBackgroundColor(colorInt)
        val controlsColor = getContrastFontColor(colorInt)
        // As the scroll view of a note, the list has the discreet fast scroller
        binding.MainListView.addFastScroll(this, controlsColor, scrollHelper)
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

        /** Kinds of the rows of the list, see [rowKey]. */
        private const val ROW_HEADER = 0
        private const val ROW_ITEM = 1
        private const val ROW_FOOTER = 2
        private const val ROW_CHECKED_ITEM = 3
        private const val ROW_AUDIO = 4
    }
}
