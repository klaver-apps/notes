package com.klaver.notes.presentation.activity.note

import android.app.Activity
import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.notes.data.EditorNewNotes
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.sync.NotesBeingEdited
import com.klaver.notes.presentation.activity.main.MainActivity
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import com.klaver.notes.test.database
import com.klaver.notes.test.koinOnThisApplication
import com.klaver.notes.test.unstickComposeUiDispatchers
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * A6 of 21e (21b.5, A5 of 21b, choice of the user): a new note, list or document that an editor
 * created in the database when it opened, and that the system killed with the app before it was
 * closed, stays empty in the lists ("Empty note"). It is deleted by itself at the next start of the
 * app, as the editor deletes it when it is closed. A note that is not empty stays, as an empty note
 * that no editor created, and the note of an editor still open.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class EmptyNotesLeftByEditorsTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    /** The editors left open: the process "killed" with them. */
    private val editors = mutableListOf<ActivityController<out Activity>>()

    @Before
    fun setUp() {
        // The dispatcher of Compose left waiting by a test before (see ComposeUiDispatcherTest)
        unstickComposeUiDispatchers()
        koinOnThisApplication()
        NotesBeingEdited.clear()
    }

    @After
    fun tearDown() {
        // Destroyed without being closed (no save, no deletion), as when the system kills them
        editors.forEach { it.pause().stop().destroy() }
        ShadowLooper.idleMainLooper()
        EditorNewNotes.forgetThisProcess()
        NotesBeingEdited.clear()
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
    }

    private fun idle() {
        repeat(4) {
            ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
            Thread.sleep(40)
        }
    }

    private fun notes(): List<BaseNote> =
        runBlocking(Dispatchers.IO) { database.getBaseNoteDao().getAll() }

    /** Opens the editor [type] on a new note, left open: returns the id of the note it created. */
    private fun <T : Activity> newNoteIn(type: Class<T>): Long {
        val before = notes().map { it.id }.toSet()
        editors += Robolectric.buildActivity(type, Intent(context, type)).setup()
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (true) {
            idle()
            val created = notes().map { it.id }.filter { it !in before }
            if (created.isNotEmpty()) return created.single()
            check(System.nanoTime() < deadline) { "No note created by ${type.simpleName}" }
        }
    }

    /** The app started again, in a new process: its main screen. */
    private fun startTheAppAgain(until: (List<BaseNote>) -> Boolean) {
        ActivityScenario.launch(MainActivity::class.java).use {
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
            while (!until(notes())) {
                if (System.nanoTime() > deadline) break
                idle()
            }
            idle()
        }
    }

    @Test
    fun theEmptyNotesOfEditorsKilledWithTheAppAreDeletedAtTheNextStart() {
        val note = newNoteIn(EditNoteActivity::class.java)
        val list = newNoteIn(EditListActivity::class.java)
        val document = newNoteIn(EditDocumentActivity::class.java)
        val titled = newNoteIn(EditNoteActivity::class.java)
        runBlocking(Dispatchers.IO) {
            val dao = database.getBaseNoteDao()
            dao.insert(dao.get(titled)!!.copy(title = "Code du portail"))
        }
        // Empty, but not made by an editor (received from the computer, restored…)
        val received =
            runBlocking(Dispatchers.IO) {
                database.getBaseNoteDao().insert(createBaseNote(type = Type.NOTE))
            }
        assertThat(notes().map { it.id }).contains(note, list, document, titled, received)

        // The process killed: nothing of its editors is left in memory
        EditorNewNotes.forgetThisProcess()
        startTheAppAgain { notes().size == 2 }

        assertThat(notes().map { it.id }).containsExactlyInAnyOrder(titled, received)
    }

    @Test
    fun theEmptyNoteOfAnEditorStillOpenIsKept() {
        val killed = newNoteIn(EditNoteActivity::class.java)
        EditorNewNotes.forgetThisProcess()
        // Opened in the new process (restored, or opened from a widget), still open
        val open = newNoteIn(EditNoteActivity::class.java)

        startTheAppAgain { notes().size == 1 }

        assertThat(notes().map { it.id }).containsExactly(open)
        assertThat(killed).isNotEqualTo(open)
    }

    /**
     * An editor killed with the app is restored on its note when the user comes back to it (its
     * saved state keeps the id of the note): that note is not deleted under it.
     */
    @Test
    fun theEmptyNoteOfAnEditorRestoredIsKept() {
        val restored = newNoteIn(EditNoteActivity::class.java)
        val killed = newNoteIn(EditNoteActivity::class.java)
        EditorNewNotes.forgetThisProcess()
        editors +=
            Robolectric.buildActivity(
                    EditNoteActivity::class.java,
                    Intent(context, EditNoteActivity::class.java)
                        .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, restored),
                )
                .setup()
        idle()

        startTheAppAgain { notes().size == 1 }

        assertThat(notes().map { it.id }).containsExactly(restored)
        assertThat(killed).isNotEqualTo(restored)
    }
}
