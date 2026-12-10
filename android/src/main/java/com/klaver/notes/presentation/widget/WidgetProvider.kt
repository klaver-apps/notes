package com.klaver.notes.presentation.widget

import android.app.Application
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.util.Log
import android.widget.RemoteViews
import androidx.room.withTransaction
import com.klaver.commons.R as CommonsR
import com.klaver.commons.extensions.baseConfig
import com.klaver.commons.helpers.THEME_MODE_DARK
import com.klaver.commons.helpers.THEME_MODE_LIGHT
import com.klaver.notes.NotesApplication
import com.klaver.notes.R
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.dao.BaseNoteDao
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.activity.ConfigureWidgetActivity
import com.klaver.notes.presentation.activity.note.EditActivity.Companion.EXTRA_SELECTED_BASE_NOTE
import com.klaver.notes.presentation.activity.note.EditListActivity
import com.klaver.notes.presentation.activity.note.EditNoteActivity
import com.klaver.notes.presentation.extractColor
import com.klaver.notes.presentation.getContrastFontColor
import com.klaver.notes.presentation.view.note.listitem.findChildrenPositions
import com.klaver.notes.presentation.view.note.listitem.findParentPosition
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.utils.embedIntentExtras
import com.klaver.notes.utils.getOpenNotePendingIntent
import com.klaver.notes.utils.isSystemInDarkMode
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class WidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_NOTES_MODIFIED,
            Intent.ACTION_LOCALE_CHANGED -> {
                val app = context.applicationContext as NotesApplication
                val preferences = NotesPreferences.getInstance(app)
                val noteIds = intent.getLongArrayExtra(EXTRA_MODIFIED_NOTES)
                if (noteIds != null) {
                    updateWidgets(
                        context,
                        noteIds,
                        locked = preferences.isLockEnabled && app.locked.value,
                    )
                }
            }
            ACTION_OPEN_NOTE -> openActivity(context, intent, EditNoteActivity::class.java)
            ACTION_OPEN_LIST -> openActivity(context, intent, EditListActivity::class.java)
            ACTION_CHECKED_CHANGED -> checkChanged(intent, context)
            ACTION_SELECT_NOTE -> openActivity(context, intent, ConfigureWidgetActivity::class.java)
        }
    }

    @OptIn(DelicateCoroutinesApi::class)
    private fun checkChanged(intent: Intent, context: Context) {
        val noteId = intent.getLongExtra(EXTRA_SELECTED_BASE_NOTE, 0)
        val position = intent.getIntExtra(EXTRA_POSITION, 0)
        val checked = intent.getBooleanExtra(RemoteViews.EXTRA_CHECKED, false)
        val database = NotesDatabase.getDatabase(context.applicationContext as Application).value
        val pendingResult = goAsync()
        GlobalScope.launch {
            withContext(Dispatchers.IO) {
                try {
                    checkItem(database ?: return@withContext, noteId, position, checked)
                } catch (e: IllegalArgumentException) {
                    // Deleted, or changed, while being updated (BaseNoteDao.updateChecked)
                    Log.w(TAG, "checkChanged: the note $noteId changed", e)
                } catch (e: IndexOutOfBoundsException) {
                    Log.w(TAG, "checkChanged: the note $noteId changed", e)
                } finally {
                    val app = context.applicationContext as NotesApplication
                    val preferences = NotesPreferences.getInstance(app)
                    updateWidgets(
                        context,
                        longArrayOf(noteId),
                        locked = preferences.isLockEnabled && app.locked.value,
                    )
                    pendingResult.finish()
                }
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val app = context.applicationContext as Application
        val preferences = NotesPreferences.getInstance(app)

        appWidgetIds.forEach { id -> preferences.deleteWidget(id) }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val app = context.applicationContext as NotesApplication
        val preferences = NotesPreferences.getInstance(app)

        appWidgetIds.forEach { id ->
            val noteId = preferences.getWidgetData(id)
            val noteType = preferences.getWidgetNoteType(id) ?: return
            updateWidget(
                app,
                appWidgetManager,
                id,
                noteId,
                noteType,
                locked = preferences.isLockEnabled && app.locked.value,
            )
        }
    }

    companion object {
        /**
         * Checks or unchecks the item [position] of the list [noteId], as its box in the widget
         * asks: with its subtasks for a task, with its task for a subtask (the last one checked
         * checks the task, one unchecked unchecks it).
         *
         * The list is read and written in one transaction: the editor is not open, nothing holds
         * the note, and a version received from another device between the read and the write would
         * be written over (the item added on the computer lost on both devices, sous-étape 25). The
         * synchronisation writes before this transaction or after it, and merges.
         *
         * The widget can show a note that no longer is as it shows it: deleted for ever (the widget
         * is only refreshed once the undo snackbar is gone), or with fewer items. Nothing is done
         * then (`false`), or an [IllegalArgumentException] / [IndexOutOfBoundsException] is thrown
         * and nothing is written.
         *
         * @param dao the DAO of [database] (the tests give one that lets them come between a read
         *   and the write)
         */
        internal suspend fun checkItem(
            database: NotesDatabase,
            noteId: Long,
            position: Int,
            checked: Boolean,
            dao: BaseNoteDao = database.getBaseNoteDao(),
        ): Boolean = database.withTransaction {
            val note = dao.get(noteId)
            val item = note?.items?.getOrNull(position)
            if (item == null) {
                Log.w(TAG, "checkChanged: no item $position in the note $noteId")
                return@withTransaction false
            }
            if (item.isChild) {
                changeChildChecked(note, position, checked, dao, noteId)
            } else {
                val childrenPositions = note.items.findChildrenPositions(position)
                dao.updateChecked(noteId, childrenPositions + position, checked, touched = position)
            }
            true
        }

        private suspend fun changeChildChecked(
            note: BaseNote,
            childPosition: Int,
            checked: Boolean,
            baseNoteDao: BaseNoteDao,
            noteId: Long,
        ) {
            val parentPosition =
                note.items.findParentPosition(childPosition)
                    ?: return baseNoteDao.updateChecked(noteId, childPosition, checked)
            val parent = note.items[parentPosition]
            val childrenPositions = note.items.findChildrenPositions(parentPosition)
            if (parent.checked != checked) {
                if (checked) {
                    // If the last unchecked child is being checked also check parent
                    if (childrenPositions.none { !note.items[it].checked && it != childPosition }) {
                        baseNoteDao.updateChecked(
                            noteId,
                            listOf(childPosition, parentPosition),
                            true,
                        )
                    } else {
                        baseNoteDao.updateChecked(noteId, childPosition, true)
                    }
                } else {
                    if (parent.checked) {
                        // If any child is unchecked the parent is unchecked too, keeping when it
                        // was started (shown in progress by its subtask)
                        baseNoteDao.updateChecked(
                            noteId,
                            listOf(childPosition, parentPosition),
                            false,
                            touched = childPosition,
                            keepStarted = parentPosition,
                        )
                    } else {
                        baseNoteDao.updateChecked(noteId, childPosition, false)
                    }
                }
            } else {
                baseNoteDao.updateChecked(noteId, childPosition, false)
            }
        }

        private const val TAG = "WidgetProvider"

        fun updateWidgets(context: Context, noteIds: LongArray? = null, locked: Boolean) {
            val app = context.applicationContext as Application
            val preferences = NotesPreferences.getInstance(app)

            val manager = AppWidgetManager.getInstance(context)
            val updatableWidgets = preferences.getUpdatableWidgets(noteIds)

            updatableWidgets.forEach { (id, noteId) ->
                updateWidget(
                    app,
                    manager,
                    id,
                    noteId,
                    preferences.getWidgetNoteType(id),
                    locked = locked,
                )
            }
        }

        fun updateWidget(
            context: ContextWrapper,
            manager: AppWidgetManager,
            id: Int,
            noteId: Long,
            noteType: Type?,
            locked: Boolean = false,
        ) {
            // Widgets displaying the same note share the same factory since only the noteId is
            // embedded
            val intent = Intent(context, WidgetService::class.java)
            intent.putExtra(EXTRA_SELECTED_BASE_NOTE, noteId)
            intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            intent.embedIntentExtras()

            MainScope().launch {
                val database = NotesDatabase.getDatabase(context).value ?: return@launch
                val (color, hidden) =
                    withContext(Dispatchers.IO) {
                        val dao = database.getBaseNoteDao()
                        // A note a widget can't show is as a note that is gone: the widget asks
                        // for another one
                        val shown = dao.getTypeOfNote(noteId)?.let(::canShow) == true
                        dao.getColorOfNote(noteId)?.takeIf { shown } to
                            (dao.isHidden(noteId) == true)
                    }
                if (color == null) {
                    val app = context.applicationContext as Application
                    val preferences = NotesPreferences.getInstance(app)
                    preferences.deleteWidget(id)
                    val view =
                        RemoteViews(context.packageName, R.layout.widget).apply {
                            setRemoteAdapter(R.id.ListView, intent)
                            setEmptyView(R.id.ListView, R.id.Empty)
                            setOnClickPendingIntent(
                                R.id.Empty,
                                Intent(context, WidgetProvider::class.java)
                                    .apply {
                                        action = ACTION_SELECT_NOTE
                                        data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
                                    }
                                    .asPendingIntent(context),
                            )
                            setPendingIntentTemplate(
                                R.id.ListView,
                                Intent(context, WidgetProvider::class.java)
                                    .asPendingIntent(context),
                            )
                        }
                    manager.updateAppWidget(id, view)
                    manager.notifyAppWidgetViewDataChanged(id, R.id.ListView)
                    return@launch
                }
                // A hidden note never shows its content: opening it asks for the screen lock
                if (!locked && !hidden) {
                    val view =
                        RemoteViews(context.packageName, R.layout.widget).apply {
                            setRemoteAdapter(R.id.ListView, intent)
                            setEmptyView(R.id.ListView, R.id.Empty)
                            setOnClickPendingIntent(
                                R.id.Empty,
                                Intent(context, WidgetProvider::class.java)
                                    .apply {
                                        action = ACTION_SELECT_NOTE
                                        data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
                                    }
                                    .asPendingIntent(context),
                            )
                            setPendingIntentTemplate(
                                R.id.ListView,
                                Intent(context, WidgetProvider::class.java)
                                    .asPendingIntent(context),
                            )

                            noteType?.let {
                                setOnClickPendingIntent(
                                    R.id.Layout,
                                    Intent(context, WidgetProvider::class.java)
                                        .setOpenNoteIntent(noteType, noteId)
                                        .asPendingIntent(context),
                                )
                            }
                            val preferences = NotesPreferences.getInstance(context)
                            val (backgroundColor, _) =
                                context.extractWidgetColors(color, preferences)
                            setInt(R.id.Layout, "setBackgroundColor", backgroundColor)
                        }
                    manager.updateAppWidget(id, view)
                    manager.notifyAppWidgetViewDataChanged(id, R.id.ListView)
                } else {
                    val view =
                        RemoteViews(context.packageName, R.layout.widget_locked).apply {
                            noteType?.let {
                                val lockedPendingIntent =
                                    context.getOpenNotePendingIntent(noteId, noteType)
                                setOnClickPendingIntent(R.id.Layout, lockedPendingIntent)
                                setOnClickPendingIntent(R.id.Text, lockedPendingIntent)
                            }
                            setTextViewCompoundDrawablesRelative(
                                R.id.Text,
                                0,
                                R.drawable.lock_big,
                                0,
                                0,
                            )
                        }
                    manager.updateAppWidget(id, view)
                }
            }
        }

        /** Whether a widget can show a note of [type]: never a document (D28). */
        fun canShow(type: Type): Boolean = type != Type.DOCUMENT

        fun getWidgetOpenNoteIntent(noteType: Type, noteId: Long): Intent {
            return Intent().setOpenNoteIntent(noteType, noteId)
        }

        fun getWidgetCheckedChangeIntent(listNoteId: Long, position: Int): Intent {
            return Intent().apply {
                action = ACTION_CHECKED_CHANGED
                putExtra(EXTRA_POSITION, position)
                putExtra(EXTRA_SELECTED_BASE_NOTE, listNoteId)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
        }

        private fun Intent.setOpenNoteIntent(noteType: Type, noteId: Long) = apply {
            action =
                when (noteType) {
                    Type.LIST -> ACTION_OPEN_LIST
                    Type.NOTE,
                    Type.DOCUMENT -> ACTION_OPEN_NOTE
                }
            putExtra(EXTRA_SELECTED_BASE_NOTE, noteId)
            data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
        }

        private fun Intent.asPendingIntent(context: Context): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                0,
                this,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )

        fun Context.extractWidgetColors(
            color: String,
            preferences: NotesPreferences,
        ): Pair<Int, Int> {
            // Widgets are rendered with the application context, which does not follow the
            // in-app night mode: derive it from the theme preference instead.
            val darkMode = isWidgetInDarkMode(preferences)
            // Note without colour: Ardoise token `surface` of the mode (light / dark) of the widget
            val backgroundColor =
                if (color == BaseNote.COLOR_DEFAULT) {
                    ardoiseColorFor(CommonsR.color.ardoise_surface, darkMode)
                } else extractColor(color, darkMode)
            return Pair(backgroundColor, getContrastFontColor(backgroundColor))
        }

        /** Value of an Ardoise colour token for the light or dark mode asked for. */
        private fun Context.ardoiseColorFor(colorResId: Int, darkMode: Boolean): Int {
            val configuration =
                Configuration(resources.configuration).apply {
                    uiMode =
                        (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                            if (darkMode) Configuration.UI_MODE_NIGHT_YES
                            else Configuration.UI_MODE_NIGHT_NO
                }
            return createConfigurationContext(configuration).getColor(colorResId)
        }

        @Suppress("UNUSED_PARAMETER")
        private fun Context.isWidgetInDarkMode(preferences: NotesPreferences) =
            when (baseConfig.themeMode) {
                THEME_MODE_DARK -> true
                THEME_MODE_LIGHT -> false
                else -> isSystemInDarkMode()
            }

        private fun openActivity(context: Context, originalIntent: Intent, clazz: Class<*>) {
            val id = originalIntent.getLongExtra(EXTRA_SELECTED_BASE_NOTE, 0)
            val widgetId = originalIntent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
            context.startActivity(createIntent(context, clazz, id, widgetId, originalIntent))
        }

        private fun createIntent(
            context: Context,
            clazz: Class<*>,
            noteId: Long,
            widgetId: Int,
            originalIntent: Intent? = null,
        ): Intent {
            val intent = Intent(context, clazz)
            intent.putExtra(EXTRA_SELECTED_BASE_NOTE, noteId)
            intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            originalIntent?.let { intent.data = it.data }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            return intent
        }

        fun sendBroadcast(context: Context, ids: LongArray) =
            Intent(context, WidgetProvider::class.java).apply {
                action = ACTION_NOTES_MODIFIED
                putExtra(EXTRA_MODIFIED_NOTES, ids)
                context.sendBroadcast(this)
            }

        fun getWidgetSelectNoteIntent(id: Int) =
            Intent(ACTION_SELECT_NOTE).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }

        private const val EXTRA_MODIFIED_NOTES = "com.philkes.notallyx.EXTRA_MODIFIED_NOTES"
        private const val ACTION_NOTES_MODIFIED = "com.philkes.notallyx.ACTION_NOTE_MODIFIED"

        const val ACTION_OPEN_NOTE = "com.philkes.notallyx.ACTION_OPEN_NOTE"
        const val ACTION_OPEN_LIST = "com.philkes.notallyx.ACTION_OPEN_LIST"
        const val ACTION_SELECT_NOTE = "com.philkes.notallyx.ACTION_SELECT_NOTE"

        const val ACTION_CHECKED_CHANGED = "com.philkes.notallyx.ACTION_CHECKED_CHANGED"
        const val EXTRA_POSITION = "notallyx.intent.extra.com.philkes.notallyx.EXTRA_POSITION"
    }
}
