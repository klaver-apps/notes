package com.klaver.notes.presentation.activity.note

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.databinding.ActivityPickNoteBinding
import com.klaver.notes.presentation.activity.LockedActivity
import com.klaver.notes.presentation.collectIn
import com.klaver.notes.presentation.createItemsFromNotes
import com.klaver.notes.presentation.view.main.BaseNoteAdapter
import com.klaver.notes.presentation.view.main.BaseNoteVHPreferences
import com.klaver.notes.presentation.view.main.createCallback
import com.klaver.notes.presentation.view.misc.ItemListener
import com.klaver.notes.presentation.view.misc.StableStaggeredGridLayoutManager
import com.klaver.notes.presentation.viewmodel.preference.NotesView
import com.klaver.notes.presentation.viewmodel.preference.TimeFormat
import com.klaver.notes.presentation.viewmodel.preference.cardDate
import com.klaver.notes.presentation.widget.WidgetProvider
import com.klaver.notes.utils.getCurrentImagesDirectory
import java.util.Collections
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

open class PickNoteActivity : LockedActivity<ActivityPickNoteBinding>(), ItemListener {

    protected lateinit var adapter: BaseNoteAdapter

    private val excludedNoteId by lazy { intent.getLongExtra(EXTRA_EXCLUDE_NOTE_ID, -1L) }

    /** Whether a document can be picked: for a link, not for a widget (D28). */
    protected open val documentsPickable = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPickNoteBinding.inflate(layoutInflater)
        setContentView(binding.root)
        configureEdgeToEdgeInsets()

        val result = Intent()
        setResult(RESULT_CANCELED, result)

        adapter =
            with(preferences) {
                BaseNoteAdapter(
                    Collections.emptySet(),
                    cardDate.dateFormat,
                    TimeFormat.NONE,
                    { adapter -> notesSorting.value.createCallback(adapter) },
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
                    application.getCurrentImagesDirectory(),
                    this@PickNoteActivity,
                )
            }

        binding.MainListView.apply {
            adapter = this@PickNoteActivity.adapter
            setHasFixedSize(true)
            layoutManager =
                if (preferences.notesView.value == NotesView.GRID) {
                    StableStaggeredGridLayoutManager(2)
                } else LinearLayoutManager(this@PickNoteActivity)
        }

        NotesDatabase.getDatabase(this.application).collectIn(this) { database ->
            val notes =
                database?.let { db ->
                    withContext(Dispatchers.IO) {
                        val raw =
                            db.getBaseNoteDao().getAllNotes().filter {
                                canPick(it, excludedNoteId, documentsPickable)
                            }
                        this@PickNoteActivity.createItemsFromNotes(raw)
                    }
                } ?: return@collectIn
            adapter.submitList(notes)
            binding.EmptyView.visibility = if (notes.isEmpty()) View.VISIBLE else View.GONE
        }
    }

    private fun configureEdgeToEdgeInsets() {
        // 1. Enable edge-to-edge display for the activity window.

        // 3. Apply window insets to specific views to prevent content from being obscured.
        // Set an OnApplyWindowInsetsListener on the root layout.
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val systemBarsInsets = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val imeInsets = insets.getInsets(WindowInsetsCompat.Type.ime())

            // Adjust the top margin of the Toolbar to account for the status bar.
            binding.Toolbar.apply {
                (layoutParams as ViewGroup.MarginLayoutParams).topMargin = systemBarsInsets.top
                requestLayout()
            }

            // Apply padding to the RecyclerView and EmptyView to account for the navigation bar and
            // keyboard.
            // Preserve existing horizontal padding.
            binding.MainListView.apply {
                setPadding(
                    paddingLeft,
                    paddingTop,
                    paddingRight,
                    systemBarsInsets.bottom + imeInsets.bottom,
                )
            }
            binding.EmptyView.apply {
                setPadding(
                    paddingLeft,
                    paddingTop,
                    paddingRight,
                    systemBarsInsets.bottom + imeInsets.bottom,
                )
            }
            insets
        }
    }

    override fun onClick(position: Int) {
        if (position != -1) {
            val note = (adapter.getItem(position) as BaseNote)
            val success = Intent()
            success.putExtra(EXTRA_PICKED_NOTE_ID, note.id)
            success.putExtra(EXTRA_PICKED_NOTE_TITLE, note.title)
            success.putExtra(EXTRA_PICKED_NOTE_TYPE, note.type.name)
            setResult(RESULT_OK, success)
            finish()
        }
    }

    override fun onLongClick(position: Int) {}

    companion object {
        /**
         * Whether [note] is offered: never the note [excludedNoteId] (the one a link is made from),
         * never a hidden note (widgets and links), a document only if [documents].
         */
        internal fun canPick(note: BaseNote, excludedNoteId: Long, documents: Boolean): Boolean =
            note.id != excludedNoteId &&
                !note.hidden &&
                (documents || WidgetProvider.canShow(note.type))

        const val EXTRA_EXCLUDE_NOTE_ID = "notallyx.intent.extra.EXCLUDE_NOTE_ID"

        const val EXTRA_PICKED_NOTE_ID = "notallyx.intent.extra.PICKED_NOTE_ID"
        const val EXTRA_PICKED_NOTE_TITLE = "notallyx.intent.extra.PICKED_NOTE_TITLE"
        const val EXTRA_PICKED_NOTE_TYPE = "notallyx.intent.extra.PICKED_NOTE_TYPE"
    }
}
