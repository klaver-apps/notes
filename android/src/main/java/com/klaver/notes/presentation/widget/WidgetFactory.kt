package com.klaver.notes.presentation.widget

import android.content.res.ColorStateList
import android.graphics.Paint
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.klaver.notes.NotesApplication
import com.klaver.notes.R
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.view.note.listitem.shownInProgressSince
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.viewmodel.preference.displayBodySize
import com.klaver.notes.presentation.viewmodel.preference.displayTitleSize
import com.klaver.notes.presentation.widget.WidgetProvider.Companion.extractWidgetColors
import com.klaver.notes.presentation.widget.WidgetProvider.Companion.getWidgetCheckedChangeIntent
import com.klaver.notes.presentation.widget.WidgetProvider.Companion.getWidgetOpenNoteIntent
import com.klaver.notes.presentation.widget.WidgetProvider.Companion.getWidgetSelectNoteIntent
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class WidgetFactory(
    private val app: NotesApplication,
    private val id: Long,
    private val widgetId: Int,
) : RemoteViewsService.RemoteViewsFactory, KoinComponent {

    private var baseNote: BaseNote? = null
    private var database: NotesDatabase? = null
    private val preferences: NotesPreferences by inject()

    init {
        database = NotesDatabase.getDatabase(app).value
    }

    override fun onCreate() {}

    override fun onDestroy() {}

    override fun getCount(): Int {
        val copy = baseNote
        return if (copy != null) {
            when (copy.type) {
                Type.NOTE,
                Type.DOCUMENT -> 1
                Type.LIST -> 1 + copy.items.size
            }
        } else 0
    }

    /** Since when each item of the list is shown in progress, see [shownInProgressSince]. */
    private var shownInProgress: List<Long?> = emptyList()

    override fun onDataSetChanged() {
        database = NotesDatabase.getDatabase(app).value
        // A hidden note never shows its content (the widget is locked, see WidgetProvider), a
        // document is never shown (D28)
        baseNote =
            database?.getBaseNoteDao()?.get(id)?.takeUnless {
                it.hidden || !WidgetProvider.canShow(it.type)
            }
        shownInProgress = baseNote?.items?.shownInProgressSince() ?: emptyList()
    }

    override fun getViewAt(position: Int): RemoteViews {
        val copy = baseNote
        requireNotNull(copy, { "baseNote is null" })

        return when (copy.type) {
            // (a document is never shown: see onDataSetChanged)
            Type.NOTE,
            Type.DOCUMENT -> getNoteView(copy)
            Type.LIST -> {
                if (position > 0) {
                    getListItemView(position - 1, copy)
                } else getListHeaderView(copy)
            }
        }
    }

    private fun getNoteView(note: BaseNote): RemoteViews {
        return RemoteViews(app.packageName, R.layout.widget_note).apply {
            val textSize = preferences.textSizeNoteEditor.value
            setTextViewTextSize(R.id.Title, TypedValue.COMPLEX_UNIT_SP, textSize.displayTitleSize)
            setTextViewText(R.id.Title, note.title)

            val bodyTextSize = textSize.displayBodySize

            setTextViewTextSize(R.id.Note, TypedValue.COMPLEX_UNIT_SP, bodyTextSize)
            if (note.body.isNotEmpty()) {
                setTextViewText(R.id.Note, note.body)
                setViewVisibility(R.id.Note, View.VISIBLE)
            } else setViewVisibility(R.id.Note, View.GONE)

            setOnClickFillInIntent(R.id.ChangeNote, getWidgetSelectNoteIntent(widgetId))
            setOnClickFillInIntent(R.id.LinearLayout, getWidgetOpenNoteIntent(note.type, note.id))

            val (_, controlsColor) = app.extractWidgetColors(note.color, preferences)
            setTextViewsTextColor(listOf(R.id.Title, R.id.Note), controlsColor)
            setImageViewColor(R.id.ChangeNote, controlsColor)
        }
    }

    private fun getListHeaderView(list: BaseNote): RemoteViews {
        return RemoteViews(app.packageName, R.layout.widget_list_header).apply {
            setTextViewTextSize(
                R.id.Title,
                TypedValue.COMPLEX_UNIT_SP,
                preferences.textSizeNoteEditor.value.displayTitleSize,
            )
            setTextViewText(R.id.Title, list.title)
            setOnClickFillInIntent(R.id.ChangeNote, getWidgetSelectNoteIntent(widgetId))
            val openNoteWidgetIntent = getWidgetOpenNoteIntent(list.type, list.id)
            setOnClickFillInIntent(R.id.LinearLayout, openNoteWidgetIntent)
            setOnClickFillInIntent(R.id.Title, openNoteWidgetIntent)

            val (_, controlsColor) = app.extractWidgetColors(list.color, preferences)
            setTextViewsTextColor(listOf(R.id.Title), controlsColor)
            setImageViewColor(R.id.ChangeNote, controlsColor)
        }
    }

    private fun getListItemView(index: Int, list: BaseNote): RemoteViews {
        val item = list.items[index]
        // A task is shown in progress while one of its subtasks is
        val inProgress = shownInProgress.getOrNull(index) != null
        if (inProgress) return getInProgressItemView(index, item, list)
        val view =
            if (item.isChild) {
                RemoteViews(app.packageName, R.layout.widget_list_child_item)
            } else {
                RemoteViews(app.packageName, R.layout.widget_list_item)
            }
        return view.apply {
            val (_, controlsColor) = app.extractWidgetColors(list.color, preferences)
            // minSdk 36 : case à cocher interactive des widgets (API 31+)
            setListItemTextView(item, R.id.CheckBox, controlsColor)
            setCompoundButtonChecked(R.id.CheckBox, item.checked)
            val checkIntent = getWidgetCheckedChangeIntent(list.id, index)
            setOnCheckedChangeResponse(
                R.id.CheckBox,
                RemoteViews.RemoteResponse.fromFillInIntent(checkIntent),
            )
            setColorStateList(
                R.id.CheckBox,
                "setButtonTintList",
                ColorStateList.valueOf(controlsColor),
            )
            setTextViewsTextColor(listOf(R.id.Title), controlsColor)
        }
    }

    /**
     * An item in progress: the check box of a RemoteViews can't show the half box, an image does. A
     * touch checks it, as a touch on the box of the editor; no long press from the widget.
     */
    private fun getInProgressItemView(index: Int, item: ListItem, list: BaseNote): RemoteViews {
        val layout =
            if (item.isChild) R.layout.widget_list_child_item_in_progress
            else R.layout.widget_list_item_in_progress
        return RemoteViews(app.packageName, layout).apply {
            val (_, controlsColor) = app.extractWidgetColors(list.color, preferences)
            setListItemTextView(item, R.id.CheckBox, controlsColor)
            setImageViewColor(R.id.InProgressBox, controlsColor)
            setContentDescription(
                R.id.LinearLayout,
                app.getString(R.string.item_in_progress_description, item.body),
            )
            setOnClickFillInIntent(
                R.id.LinearLayout,
                getWidgetCheckedChangeIntent(list.id, index)
                    .putExtra(RemoteViews.EXTRA_CHECKED, true),
            )
        }
    }

    private fun RemoteViews.setListItemTextView(item: ListItem, textViewId: Int, fontColor: Int) {
        setTextViewTextSize(
            textViewId,
            TypedValue.COMPLEX_UNIT_SP,
            preferences.textSizeNoteEditor.value.displayBodySize,
        )
        setTextViewText(textViewId, item.body)
        setInt(
            textViewId,
            "setPaintFlags",
            if (item.checked) {
                Paint.STRIKE_THRU_TEXT_FLAG or Paint.ANTI_ALIAS_FLAG
            } else {
                Paint.ANTI_ALIAS_FLAG
            },
        )
        setInt(textViewId, "setTextColor", fontColor)
    }

    private fun RemoteViews.setTextViewsTextColor(viewIds: List<Int>, color: Int) {
        viewIds.forEach { viewId -> setInt(viewId, "setTextColor", color) }
    }

    private fun RemoteViews.setImageViewColor(viewId: Int, color: Int) {
        setInt(viewId, "setColorFilter", color)
    }

    /** Header, item, subtask, item and subtask in progress. */
    override fun getViewTypeCount() = 5

    override fun hasStableIds(): Boolean {
        return false
    }

    override fun getLoadingView(): RemoteViews? {
        return null
    }

    override fun getItemId(position: Int): Long {
        return 1
    }
}
