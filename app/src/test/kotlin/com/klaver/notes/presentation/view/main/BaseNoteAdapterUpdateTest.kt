package com.klaver.notes.presentation.view.main

import android.app.Application
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SortedList
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Item
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.createItemsFromNotes
import com.klaver.notes.presentation.view.main.sorting.BaseNoteModifiedDateSort
import com.klaver.notes.presentation.viewmodel.preference.SortDirection
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class BaseNoteAdapterUpdateTest {

    private val context = ApplicationProvider.getApplicationContext<Application>()

    private fun note(id: Long, pinned: Boolean, color: String = BaseNote.COLOR_DEFAULT) =
        BaseNote(
            id = id,
            type = Type.NOTE,
            folder = Folder.NOTES,
            color = color,
            title = "",
            pinned = pinned,
            timestamp = id,
            modifiedTimestamp = id,
            labels = emptyList(),
            body = "",
            spans = emptyList(),
            items = emptyList(),
            images = emptyList(),
            files = emptyList(),
            audios = emptyList(),
            reminders = emptyList(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    @Test
    fun `changing the color of a note only updates it, the headers are kept`() {
        val adapter =
            object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                    throw UnsupportedOperationException()

                override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {}

                override fun getItemCount() = 0
            }
        val events = mutableListOf<String>()
        adapter.registerAdapterDataObserver(
            object : RecyclerView.AdapterDataObserver() {
                override fun onItemRangeInserted(positionStart: Int, itemCount: Int) {
                    events += "inserted"
                }

                override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) {
                    events += "removed"
                }

                override fun onItemRangeMoved(fromPosition: Int, toPosition: Int, itemCount: Int) {
                    events += "moved"
                }

                override fun onItemRangeChanged(positionStart: Int, itemCount: Int) {
                    events += "changed $positionStart"
                }

                override fun onItemRangeChanged(positionStart: Int, itemCount: Int, payload: Any?) {
                    events += "changed $positionStart"
                }
            }
        )
        val list =
            SortedList(Item::class.java, BaseNoteModifiedDateSort(adapter, SortDirection.DESC))
        val notes = listOf(note(4, true), note(3, true), note(2, false), note(1, false))
        list.replaceAll(context.createItemsFromNotes(notes))
        events.clear()

        val recolored = notes.map { if (it.id == 2L) it.copy(color = "#FFAACC") else it }
        list.replaceAll(context.createItemsFromNotes(recolored))

        // [Pinned] 4 3 [Others] 2 1: only the recolored note is updated
        assertThat(events).containsExactly("changed 4")
    }
}
