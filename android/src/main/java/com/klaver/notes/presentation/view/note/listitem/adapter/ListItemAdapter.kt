package com.klaver.notes.presentation.view.note.listitem.adapter

import android.view.ViewGroup
import androidx.annotation.ColorInt
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.presentation.view.note.listitem.HighlightText
import com.klaver.notes.presentation.view.note.listitem.ListItemDragCallback
import com.klaver.notes.presentation.view.note.listitem.ListManager
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.viewmodel.preference.TextSizeSp

class ListItemAdapter(
    @ColorInt var backgroundColor: Int,
    private val textSize: TextSizeSp,
    elevation: Float,
    private val preferences: NotesPreferences,
    private val listManager: ListManager,
    private val isCheckedListAdapter: Boolean,
) : ListAdapter<ListItem, ListItemVH>(DIFF_CALLBACK), HighlightText {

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
            override fun getItem(position: Int): ListItem = this@ListItemAdapter.getItem(position)
        }

    var viewMode: NoteViewMode = NoteViewMode.EDIT
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    lateinit var items: MutableList<ListItem>
        private set

    override fun submitList(list: MutableList<ListItem>?) {
        list?.let { items = it }
        super.submitList(list)
    }

    override fun submitList(list: MutableList<ListItem>?, commitCallback: Runnable?) {
        list?.let { items = it }
        super.submitList(list, commitCallback)
    }

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        itemAdapterBase.onAttachedToRecyclerView(recyclerView)
    }

    override fun onBindViewHolder(holder: ListItemVH, position: Int) {
        itemAdapterBase.onBindViewHolder(holder, position, viewMode)
    }

    override fun onBindViewHolder(holder: ListItemVH, position: Int, payloads: List<Any>) {
        // Indented or unindented while written: the cursor stays where it was
        holder.keepingCursor(INDENT_CHANGED in payloads) {
            itemAdapterBase.onBindViewHolder(
                holder,
                position,
                viewMode,
                foldToggled = FOLD_CHECKED_SUBTASKS in payloads,
            )
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        itemAdapterBase.onCreateViewHolder(parent, viewType)

    override fun onViewAttachedToWindow(holder: ListItemVH) =
        itemAdapterBase.onViewAttachedToWindow(holder)

    override fun onViewRecycled(holder: ListItemVH) = itemAdapterBase.onViewRecycled(holder)

    /** Whether the row of the item at [position] is folded away: the list doesn't lay it out. */
    internal fun isHidden(position: Int) = itemAdapterBase.isHidden(position)

    /**
     * The drag of the items: the room it adds around them, see [ListItemDragCallback.roomAbove].
     */
    internal val dragCallback: ListItemDragCallback
        get() = itemAdapterBase.callback

    internal fun setBackgroundColor(@ColorInt color: Int) =
        itemAdapterBase.setBackgroundColor(color)

    internal fun clearHighlights() = itemAdapterBase.clearHighlights()

    override fun highlightText(highlight: ListItemHighlight) =
        itemAdapterBase.highlightText(highlight)

    internal fun selectHighlight(pos: Int) = itemAdapterBase.selectHighlight(pos)

    /** Unfolds the checked subtasks hiding the item at [position]: whether they were folded. */
    internal fun reveal(position: Int) = itemAdapterBase.reveal(position)

    internal fun notifyListItemChanged(id: Int) {
        val list = currentList
        val index = list.indexOfFirst { it.id == id }
        val item = list[index]
        if (item.isChild) {
            notifyItemChanged(index)
        } else {
            notifyItemRangeChanged(index, item.children.size + 1)
        }
    }

    companion object {
        private val DIFF_CALLBACK =
            object : DiffUtil.ItemCallback<ListItem>() {
                override fun areItemsTheSame(oldItem: ListItem, newItem: ListItem) =
                    oldItem.id == newItem.id

                override fun areContentsTheSame(oldItem: ListItem, newItem: ListItem) =
                    oldItem.body == newItem.body &&
                        oldItem.isChild == newItem.isChild &&
                        oldItem.checked == newItem.checked
            }
    }
}
