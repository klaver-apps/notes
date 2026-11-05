package com.klaver.notes.presentation.widget

import android.content.BroadcastReceiver
import android.os.Bundle
import android.widget.RemoteViews
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.NotesApplication
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.test.FakeAndroidKeyStore
import java.util.Collections
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBroadcastPendingResult

/**
 * A box checked in the widget of a list ([WidgetProvider.ACTION_CHECKED_CHANGED]) whose note no
 * longer is as the widget shows it: deleted forever (the widget is only refreshed once the undo
 * snackbar is gone), or with fewer items. The change runs in the background, outside of the
 * broadcast: any exception there is uncaught, and makes the app fail.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WidgetCheckChangedTest {

    private lateinit var application: NotesApplication
    private lateinit var database: NotesDatabase
    private val uncaught = Collections.synchronizedList(ArrayList<Throwable>())
    private var previousHandler: Thread.UncaughtExceptionHandler? = null

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        application = ApplicationProvider.getApplicationContext()
        NotesDatabase.clearInstance()
        database =
            Room.inMemoryDatabaseBuilder(application, NotesDatabase::class.java)
                .allowMainThreadQueries()
                .build()
                .also { NotesDatabase.postInstance(it) }
        previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, throwable -> uncaught.add(throwable) }
    }

    @After
    fun tearDown() {
        Thread.setDefaultUncaughtExceptionHandler(previousHandler)
        database.close()
        NotesDatabase.clearInstance()
    }

    private fun list(vararg items: String) =
        BaseNote(
            0,
            Type.LIST,
            Folder.DELETED,
            BaseNote.COLOR_DEFAULT,
            "List",
            false,
            0L,
            0L,
            listOf(),
            "",
            listOf(),
            items.mapIndexed { index, body ->
                ListItem(body, false, false, index, mutableListOf(), index)
            },
            listOf(),
            listOf(),
            listOf(),
            listOf(),
            NoteViewMode.EDIT,
            false,
        )

    /** The box at [position] of the note [noteId] checked in the widget, as the launcher does. */
    private fun checkInWidget(noteId: Long, position: Int) {
        val receiver = WidgetProvider()
        // As the system dispatches a broadcast (the factory of Robolectric is not public)
        val pendingResult =
            ShadowBroadcastPendingResult::class
                .java
                .getDeclaredMethod(
                    "create",
                    Int::class.java,
                    String::class.java,
                    Bundle::class.java,
                    Boolean::class.java,
                )
                .apply { isAccessible = true }
                .invoke(null, 0, null, null, false) as BroadcastReceiver.PendingResult
        BroadcastReceiver::class
            .java
            .getMethod("setPendingResult", BroadcastReceiver.PendingResult::class.java)
            .invoke(receiver, pendingResult)
        receiver.onReceive(
            application,
            WidgetProvider.getWidgetCheckedChangeIntent(noteId, position)
                .putExtra(RemoteViews.EXTRA_CHECKED, true),
        )
        shadowOf(pendingResult).future.get(5, TimeUnit.SECONDS)
        // The exception, if any, is thrown right after the end of the broadcast
        Thread.sleep(300)
    }

    // BUG-3-07

    @Test
    fun `checking a box of a note deleted forever does not make the app fail`() {
        val id = runBlocking { database.getBaseNoteDao().insert(list("A", "B")) }
        // Deleted forever from the bin: the widget still shows it during the undo snackbar
        runBlocking { database.getBaseNoteDao().delete(id) }

        checkInWidget(id, 0)

        assertEquals(listOf<Throwable>(), uncaught.toList())
    }

    @Test
    fun `checking a box the note no longer has does not make the app fail`() {
        val id = runBlocking { database.getBaseNoteDao().insert(list("A")) }

        checkInWidget(id, 3)

        assertEquals(listOf<Throwable>(), uncaught.toList())
    }

    @Test
    fun `checking a box in the widget checks the item`() {
        val id = runBlocking { database.getBaseNoteDao().insert(list("A", "B")) }

        checkInWidget(id, 1)

        assertEquals(
            listOf(false, true),
            runBlocking { database.getBaseNoteDao().get(id)!! }.items.map { it.checked },
        )
    }
}
