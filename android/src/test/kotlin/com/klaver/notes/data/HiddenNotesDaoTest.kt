package com.klaver.notes.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.toBaseNote
import com.klaver.notes.data.model.toJson
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.database
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

/**
 * The hidden notes ([BaseNote.hidden]) appear nowhere outside of them: neither in the overview, the
 * archive and the bin, nor in the views of a label, the notes without label, the reminders or the
 * search. Among them, the same folders, and their own bin. Kept by the JSON of the notes.
 */
@RunWith(AndroidJUnit4::class)
@Config(manifest = Config.NONE, sdk = [36])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class HiddenNotesDaoTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    private val dao
        get() = database.getBaseNoteDao()

    @After
    fun tearDown() {
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
    }

    private fun insert(vararg notes: BaseNote): List<Long> =
        runBlocking(Dispatchers.IO) { notes.map { dao.insert(it) } }

    private fun ids(notes: List<BaseNote>) = notes.map { it.id }.toSet()

    private fun note(
        title: String,
        hidden: Boolean,
        folder: Folder = Folder.NOTES,
        labels: List<String> = emptyList(),
        reminders: List<Reminder> = emptyList(),
    ) =
        createBaseNote(
                title = title,
                folder = folder,
                labels = labels,
                body = "Texte $title",
                reminders = reminders,
            )
            .copy(hidden = hidden)

    @Test
    fun `the hidden notes are only among the hidden notes`() = runBlocking {
        val (visible, hidden, visibleArchived, hiddenArchived) =
            insert(
                note("Visible", hidden = false),
                note("Masquée", hidden = true),
                note("Archivée", hidden = false, folder = Folder.ARCHIVED),
                note("Archivée masquée", hidden = true, folder = Folder.ARCHIVED),
            )
        assertEquals(setOf(visible), ids(dao.getByFolder(Folder.NOTES).first()))
        assertEquals(setOf(hidden), ids(dao.getByFolder(Folder.NOTES, hidden = true).first()))
        assertEquals(setOf(visibleArchived), ids(dao.getByFolder(Folder.ARCHIVED).first()))
        assertEquals(
            setOf(hiddenArchived),
            ids(dao.getByFolder(Folder.ARCHIVED, hidden = true).first()),
        )
        assertEquals(
            setOf(Folder.NOTES, Folder.ARCHIVED),
            dao.getFoldersOfHiddenNotes().first().toSet(),
        )
    }

    @Test
    fun `labels, notes without label and reminders leave the hidden notes out`() = runBlocking {
        database.getLabelDao().insert(Label("Maison", 0))
        val reminder = listOf(Reminder(1, Date(System.currentTimeMillis() + 3_600_000), null))
        val inserted =
            insert(
                note("Libellé", hidden = false, labels = listOf("Maison")),
                note("Libellé masquée", hidden = true, labels = listOf("Maison")),
                note("Sans libellé", hidden = false),
                note("Sans libellé masquée", hidden = true),
                note("Rappel", hidden = false, labels = listOf("Rappel"), reminders = reminder),
                note(
                    "Rappel masquée",
                    hidden = true,
                    labels = listOf("Rappel"),
                    reminders = reminder,
                ),
            )
        // The visible ones: the first of each pair
        assertEquals(setOf(inserted[0]), ids(dao.getByLabel("Maison").first()))
        assertEquals(setOf(inserted[2]), ids(dao.getWithoutLabel(Folder.NOTES).first()))
        assertEquals(setOf(inserted[4]), ids(dao.getAllWithReminders().first()))
    }

    @Test
    fun `the search finds the hidden notes only among them`() = runBlocking {
        val (visible, hidden) =
            insert(
                note("Courses", hidden = false, labels = listOf("Maison")),
                note("Courses secrètes", hidden = true, labels = listOf("Maison")),
            )
        assertEquals(setOf(visible), ids(dao.getByKeyword("courses", Folder.NOTES, "").first()))
        assertEquals(
            setOf(visible),
            ids(dao.getByKeyword("courses", Folder.NOTES, "Maison").first()),
        )
        assertEquals(
            setOf(hidden),
            ids(dao.getByKeyword("courses", Folder.NOTES, "", hidden = true).first()),
        )
        // The labels of the hidden notes are searched among them too
        assertEquals(
            setOf(hidden),
            ids(dao.getByKeyword("maison", Folder.NOTES, "", hidden = true).first()),
        )
    }

    @Test
    fun `each bin is emptied apart`() = runBlocking {
        val (visible, hidden) =
            insert(
                note("Supprimée", hidden = false, folder = Folder.DELETED),
                note("Supprimée masquée", hidden = true, folder = Folder.DELETED),
            )
        assertEquals(visible, dao.getDeletedNoteIds(hidden = false).single())
        assertEquals(hidden, dao.getDeletedNoteIds(hidden = true).single())

        dao.deleteFrom(Folder.DELETED, hidden = false)

        assertEquals(null, dao.get(visible))
        assertTrue(dao.get(hidden)!!.hidden)
    }

    @Test
    fun `a note hidden and shown again`() = runBlocking {
        val (id) = insert(note("Note", hidden = false))
        assertEquals(false, dao.isHidden(id))

        dao.updateHidden(longArrayOf(id), true)
        assertEquals(true, dao.isHidden(id))
        assertTrue(dao.getByFolder(Folder.NOTES).first().isEmpty())

        dao.updateHidden(longArrayOf(id), false)
        assertFalse(dao.get(id)!!.hidden)
        assertEquals(null, dao.isHidden(id + 1))
    }

    @Test
    fun `a hidden note is never pinned in the notifications again`() = runBlocking {
        insert(
            note("Épinglée masquée", hidden = true).copy(isPinnedToStatus = true),
            note("Épinglée", hidden = false).copy(isPinnedToStatus = true),
        )
        assertEquals(
            listOf("Épinglée"),
            dao.getAllPinnedToStatusNotes().map { it.title },
        )
    }

    @Test
    fun `the JSON of a note keeps it hidden`() {
        val hidden = note("Masquée", hidden = true)
        assertTrue(hidden.toJson().toBaseNote().hidden)
        val visible = note("Visible", hidden = false)
        // The JSON of the notes not hidden is as before
        assertFalse(visible.toJson().contains("hidden"))
        assertFalse(visible.toJson().toBaseNote().hidden)
    }
}
