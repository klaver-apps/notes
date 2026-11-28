package com.klaver.notes.presentation.view.main

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SortedList
import androidx.recyclerview.widget.SortedListAdapterCallback
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Header
import com.klaver.notes.data.model.Item
import com.klaver.notes.data.model.Type
import com.klaver.notes.databinding.RecyclerBaseNoteBinding
import com.klaver.notes.databinding.RecyclerHeaderBinding
import com.klaver.notes.databinding.RecyclerReminderRowBinding
import com.klaver.notes.presentation.view.main.sorting.BaseNoteColorSort
import com.klaver.notes.presentation.view.main.sorting.BaseNoteCreationDateSort
import com.klaver.notes.presentation.view.main.sorting.BaseNoteModifiedDateSort
import com.klaver.notes.presentation.view.main.sorting.BaseNoteTitleSort
import com.klaver.notes.presentation.view.main.sorting.ItemSort
import com.klaver.notes.presentation.view.misc.ItemListener
import com.klaver.notes.presentation.viewmodel.preference.DateFormat
import com.klaver.notes.presentation.viewmodel.preference.NotesSort
import com.klaver.notes.presentation.viewmodel.preference.NotesSortBy
import com.klaver.notes.presentation.viewmodel.preference.TimeFormat
import com.klaver.notes.utils.Probe
import java.io.File

class BaseNoteAdapter(
    private val selectedIds: Set<Long>,
    private val dateFormat: DateFormat,
    private val timeFormat: TimeFormat,
    private var notesSortCallback: (adapter: BaseNoteAdapter) -> SortedListAdapterCallback<Item>,
    private val preferences: BaseNoteVHPreferences,
    private val imageRoot: File?,
    private val listener: ItemListener,
    /** Notes displayed as reminder rows (time, color, title) instead of cards. */
    private val reminderRows: Boolean = false,
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private var searchKeyword: String = ""

    /** The sort of [list]. */
    private var sortCallback: SortedListAdapterCallback<Item> = notesSortCallback(this)
    private var list = SortedList(Item::class.java, sortCallback)

    override fun getItemViewType(position: Int): Int {
        return when (list[position]) {
            is Header -> VIEW_TYPE_HEADER
            is BaseNote -> if (reminderRows) VIEW_TYPE_REMINDER_ROW else VIEW_TYPE_NOTE
        }
    }

    override fun getItemCount(): Int {
        return list.size()
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        bindItem(holder, list[position])
    }

    private fun bindItem(holder: RecyclerView.ViewHolder, item: Item) {
        when (item) {
            is Header -> (holder as HeaderVH).bind(item)
            is BaseNote -> {
                if (holder is ReminderRowVH) {
                    holder.bind(item, selectedIds.contains(item.id))
                    return
                }
                (holder as BaseNoteVH).apply {
                    // Maybe created for another screen (shared pool of cards)
                    attach(dateFormat, timeFormat, preferences, listener)
                    setSearchKeyword(searchKeyword)
                    bind(
                        item,
                        imageRoot,
                        selectedIds.contains(item.id),
                        preferences.sortedBy,
                        selectedIds.isNotEmpty(),
                    )
                }
            }
        }
    }

    fun setSearchKeyword(keyword: String) {
        if (searchKeyword != keyword) {
            val oldKeyword = searchKeyword
            searchKeyword = keyword
            for (i in 0 until list.size()) {
                val item = list[i]
                if (item is BaseNote) {
                    if (matchesKeyword(item, oldKeyword) || matchesKeyword(item, keyword)) {
                        notifyItemChanged(i)
                    }
                }
            }
        }
    }

    private fun matchesKeyword(baseNote: BaseNote, keyword: String): Boolean {
        if (keyword.isBlank()) {
            return false
        }
        if (baseNote.title.contains(keyword, true)) {
            return true
        }
        if (baseNote.body.contains(keyword, true)) {
            return true
        }
        for (label in baseNote.labels) {
            if (label.contains(keyword, true)) {
                return true
            }
        }
        for (item in baseNote.items) {
            if (item.body.contains(keyword, true)) {
                return true
            }
        }
        // The text read from the pages of a document is not in the note: its card, which may show
        // it, is bound again (21b, A12)
        return baseNote.type == Type.DOCUMENT && baseNote.pages.isNotEmpty()
    }

    override fun onBindViewHolder(
        holder: RecyclerView.ViewHolder,
        position: Int,
        payloads: MutableList<Any>,
    ) {
        if (payloads.isEmpty()) {
            onBindViewHolder(holder, position)
        } else handleCheck(holder, position)
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        // Back in the pool, maybe shared by the screens: it no longer holds this screen
        (holder as? BaseNoteVH)?.detach()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return Probe.time("  create view type $viewType") { newViewHolder(parent, viewType) }
    }

    private fun newViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            VIEW_TYPE_HEADER -> {
                val binding = RecyclerHeaderBinding.inflate(inflater, parent, false)
                HeaderVH(binding)
            }
            VIEW_TYPE_REMINDER_ROW -> {
                val binding = RecyclerReminderRowBinding.inflate(inflater, parent, false)
                ReminderRowVH(binding, listener)
            }
            else -> {
                val binding = RecyclerBaseNoteBinding.inflate(inflater, parent, false)
                BaseNoteVH(binding, dateFormat, timeFormat, preferences, listener)
            }
        }
    }

    fun setNotesSort(notesSort: NotesSort) {
        setNotesSortCallback { adapter -> notesSort.createCallback(adapter) }
    }

    fun setNotesSortCallback(
        notesSortCallback: (adapter: BaseNoteAdapter) -> SortedListAdapterCallback<Item>
    ) {
        this.notesSortCallback = notesSortCallback
        replaceSortCallback(this.notesSortCallback(this))
    }

    fun getItem(position: Int): Item? {
        return list[position]
    }

    val currentList: List<Item>
        get() = list.toList()

    fun submitList(items: List<Item>) {
        // The notes sorted by their notifications are compared at the time of the list
        (sortCallback as? ItemSort)?.freezeTime()
        list.replaceAll(items)
    }

    private fun replaceSortCallback(sortCallback: SortedListAdapterCallback<Item>) {
        val mutableList = mutableListOf<Item>()
        for (i in 0 until list.size()) {
            mutableList.add(list[i])
        }
        list.clear()
        this.sortCallback = sortCallback
        list = SortedList(Item::class.java, sortCallback)
        list.addAll(mutableList)
    }

    private fun handleCheck(holder: RecyclerView.ViewHolder, position: Int) {
        // Headers are not selectable
        val baseNote = list[position] as? BaseNote ?: return
        if (holder is ReminderRowVH) {
            holder.bind(baseNote, selectedIds.contains(baseNote.id))
            return
        }
        (holder as? BaseNoteVH)?.updateCheck(
            selectedIds.contains(baseNote.id),
            baseNote.color,
            selectedIds.isNotEmpty(),
        )
    }

    private fun <T> SortedList<T>.toList(): List<T> {
        val mutableList = mutableListOf<T>()
        for (i in 0 until this.size()) {
            mutableList.add(this[i])
        }
        return mutableList.toList()
    }

    companion object {
        const val VIEW_TYPE_HEADER = 0
        const val VIEW_TYPE_NOTE = 1
        const val VIEW_TYPE_REMINDER_ROW = 2
    }
}

fun NotesSort.createCallback(adapter: RecyclerView.Adapter<*>?) =
    when (sortedBy) {
        NotesSortBy.TITLE -> BaseNoteTitleSort(adapter, sortDirection)
        NotesSortBy.MODIFIED_DATE -> BaseNoteModifiedDateSort(adapter, sortDirection)
        NotesSortBy.CREATION_DATE -> BaseNoteCreationDateSort(adapter, sortDirection)
        NotesSortBy.COLOR -> BaseNoteColorSort(adapter, sortDirection)
    }
