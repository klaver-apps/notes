package com.klaver.notes.presentation.view.note.listitem.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.ColorInt
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.NestedScrollViewItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.databinding.RecyclerListItemBinding
import com.klaver.notes.presentation.view.note.listitem.ListItemDragCallback
import com.klaver.notes.presentation.view.note.listitem.ListManager
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.viewmodel.preference.TextSizeSp

data class ListItemHighlight(
    val itemPos: Int,
    val resultPos: Int,
    val startIdx: Int,
    val endIdx: Int,
    var selected: Boolean,
)

abstract class ListItemAdapterBase(
    private val adapter: RecyclerView.Adapter<*>,
    @ColorInt var backgroundColor: Int,
    private val textSize: TextSizeSp,
    elevation: Float,
    private val preferences: NotesPreferences,
    private val listManager: ListManager,
    private val isCheckedListAdapter: Boolean,
    scrollView: NestedScrollView,
) {

    private val callback = ListItemDragCallback(elevation, listManager)
    private val touchHelper =
        NestedScrollViewItemTouchHelper(callback, scrollView).also { callback.touchHelper = it }
    private val highlights = mutableMapOf<Int, MutableList<ListItemHighlight>>()

    private var viewMode = NoteViewMode.EDIT

    fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        touchHelper.attachToRecyclerView(recyclerView)
        if (isCheckedListAdapter) return
        // Which subtask is the last of its task changes with the items around it
        val refresh = Runnable { refreshAddSubtask(recyclerView) }
        adapter.registerAdapterDataObserver(
            object : RecyclerView.AdapterDataObserver() {
                override fun onChanged() = post()

                override fun onItemRangeChanged(positionStart: Int, itemCount: Int) = post()

                override fun onItemRangeInserted(positionStart: Int, itemCount: Int) = post()

                override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) = post()

                override fun onItemRangeMoved(fromPosition: Int, toPosition: Int, itemCount: Int) =
                    post()

                private fun post() {
                    recyclerView.removeCallbacks(refresh)
                    recyclerView.post(refresh)
                }
            }
        )
        listManager.onIndentChanged = {
            recyclerView.removeCallbacks(refresh)
            recyclerView.post(refresh)
        }
        callback.onDraggingChanged = { refreshAddSubtask(recyclerView) }
    }

    /** Whether the item at [position] gets the button adding a subtask after it. */
    private fun showsAddSubtask(position: Int): Boolean {
        if (isCheckedListAdapter || viewMode != NoteViewMode.EDIT) return false
        if (position == RecyclerView.NO_POSITION || position >= adapter.itemCount) return false
        val next = if (position + 1 < adapter.itemCount) getItem(position + 1) else null
        return getItem(position).isChild && next?.isChild != true
    }

    private fun refreshAddSubtask(recyclerView: RecyclerView) {
        for (i in 0 until recyclerView.childCount) {
            val holder = recyclerView.getChildViewHolder(recyclerView.getChildAt(i))
            if (holder is ListItemVH) {
                holder.showAddSubtask(
                    showsAddSubtask(holder.absoluteAdapterPosition),
                    hidden = callback.isDragging,
                )
            }
        }
    }

    fun onBindViewHolder(holder: ListItemVH, position: Int, viewMode: NoteViewMode) {
        this.viewMode = viewMode
        val item = getItem(position)
        holder.showAddSubtask(showsAddSubtask(position), hidden = callback.isDragging)
        holder.bind(
            backgroundColor,
            item,
            position,
            highlights[position],
            preferences.listItemSorting.value,
            viewMode,
            collapsed = callback.isCollapsed(item.id),
            subtasksFolded = callback.subtasksFolded,
        )
    }

    abstract fun getItem(position: Int): ListItem

    fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ListItemVH {
        val inflater = LayoutInflater.from(parent.context)
        val binding = RecyclerListItemBinding.inflate(inflater, parent, false)
        binding.root.background = parent.background
        return ListItemVH(binding, listManager, touchHelper, textSize, isCheckedListAdapter)
    }

    internal fun setBackgroundColor(@ColorInt color: Int) {
        backgroundColor = color
        adapter.notifyDataSetChanged()
    }

    internal fun clearHighlights(): Set<Int> {
        val highlightedItemPos =
            highlights.entries.flatMap { (_, value) -> value.map { it.itemPos } }.toSet()
        highlights.clear()
        highlightedItemPos.forEach { adapter.notifyItemChanged(it) }
        return highlightedItemPos
    }

    fun highlightText(highlight: ListItemHighlight) {
        if (highlights.containsKey(highlight.itemPos)) {
            highlights[highlight.itemPos]!!.add(highlight)
        } else {
            highlights[highlight.itemPos] = mutableListOf(highlight)
        }
        adapter.notifyItemChanged(highlight.itemPos)
    }

    internal fun selectHighlight(pos: Int): Int {
        var selectedItemPos = -1
        highlights.entries.forEach { (_, value) ->
            value.forEach {
                val isSelected = it.selected
                it.selected = it.resultPos == pos
                if (isSelected != it.selected) {
                    adapter.notifyItemChanged(it.itemPos)
                }
                if (it.selected) {
                    selectedItemPos = it.itemPos
                }
            }
        }
        return selectedItemPos
    }
}
