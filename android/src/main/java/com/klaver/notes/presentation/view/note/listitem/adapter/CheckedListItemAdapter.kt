package com.klaver.notes.presentation.view.note.listitem.adapter

import android.view.ViewGroup
import androidx.annotation.ColorInt
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SortedList
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.presentation.view.note.listitem.HighlightText
import com.klaver.notes.presentation.view.note.listitem.ListManager
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.viewmodel.preference.TextSizeSp

class CheckedListItemAdapter(
    @ColorInt var backgroundColor: Int,
    private val textSize: TextSizeSp,
    elevation: Float,
    private val preferences: NotesPreferences,
    private val listManager: ListManager,
    private val isCheckedListAdapter: Boolean,
) : RecyclerView.Adapter<ListItemVH>(), HighlightText {

    private lateinit var list: SortedList<ListItem>

    private val itemAdapterBase =
        object :
            ListItemAdapterBase(
                this,
                backgroundColor,
                textSize,
                elevation,
                preferences,
                listManager,
                isCheckedListAdapter,
            ) {
            override fun getItem(position: Int): ListItem = list[position]
        }

    var viewMode: NoteViewMode = NoteViewMode.EDIT
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    internal fun setList(list: SortedList<ListItem>) {
        this.list = list
    }

    override fun getItemCount(): Int {
        return list.size()
    }

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        itemAdapterBase.onAttachedToRecyclerView(recyclerView)
    }

    override fun onBindViewHolder(holder: ListItemVH, position: Int) {
        itemAdapterBase.onBindViewHolder(holder, position, viewMode)
    }

    override fun onBindViewHolder(holder: ListItemVH, position: Int, payloads: List<Any>) {
        itemAdapterBase.onBindViewHolder(
            holder,
            position,
            viewMode,
            foldToggled = FOLD_CHECKED_SUBTASKS in payloads,
        )
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        itemAdapterBase.onCreateViewHolder(parent, viewType)

    override fun onViewAttachedToWindow(holder: ListItemVH) =
        itemAdapterBase.onViewAttachedToWindow(holder)

    override fun onViewRecycled(holder: ListItemVH) = itemAdapterBase.onViewRecycled(holder)

    /** Whether the row of the item at [position] is folded away: the list doesn't lay it out. */
    internal fun isHidden(position: Int) = itemAdapterBase.isHidden(position)

    internal fun setBackgroundColor(@ColorInt color: Int) =
        itemAdapterBase.setBackgroundColor(color)

    internal fun clearHighlights() = itemAdapterBase.clearHighlights()

    override fun highlightText(highlight: ListItemHighlight) =
        itemAdapterBase.highlightText(highlight)

    internal fun selectHighlight(pos: Int) = itemAdapterBase.selectHighlight(pos)

    /** Unfolds the task hiding the item at [position]: whether it was folded. */
    internal fun reveal(position: Int) = itemAdapterBase.reveal(position)
}
