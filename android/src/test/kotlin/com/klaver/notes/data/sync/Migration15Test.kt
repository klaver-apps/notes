package com.klaver.notes.data.sync

import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.BackupOpenHelperFactory
import com.klaver.notes.data.NotesDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * [NotesDatabase.Companion.Migration15] on a database of version 14 as the app before left it: the
 * tables of what the synchronisation keeps for the paired devices are added, empty; no note, no
 * label and nothing of their tracking is changed, and a second run keeps everything.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class Migration15Test {

    private val context = ContextWrapper(ApplicationProvider.getApplicationContext())
    private val file
        get() = context.getDatabasePath(NotesDatabase.DATABASE_NAME)

    private var opened: NotesDatabase? = null

    @After
    fun tearDown() {
        opened?.close()
        context.deleteDatabase(NotesDatabase.DATABASE_NAME)
    }

    private fun openAsTheApp(): NotesDatabase =
        NotesDatabase.builder(context, dataInPublic = false)
            .openHelperFactory(BackupOpenHelperFactory(context))
            .allowMainThreadQueries()
            .build()
            .also { opened = it }

    private fun raw(block: (SQLiteDatabase) -> Unit) {
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use(block)
    }

    private fun SQLiteDatabase.rows(table: String): List<String> =
        rawQuery("SELECT * FROM `$table` ORDER BY 1", null).use { cursor ->
            generateSequence { if (cursor.moveToNext()) cursor else null }
                .map { row ->
                    (0 until row.columnCount).joinToString("|") { row.getString(it).orEmpty() }
                }
                .toList()
        }

    private val tracked =
        listOf("BaseNote", "Label", "NoteSync", "LabelSync", "DeletedNote", "SyncState")

    @Test
    fun `the tables of the devices are added and nothing else changes`() {
        // A database of version 14 with notes, made by the app itself then set back
        openAsTheApp().let { database ->
            runBlocking {
                database.getLabelDao().insert(com.klaver.notes.data.model.Label("Travail", 0))
                database.getBaseNoteDao().insert(noteOf("Première", "Texte"))
                val second = database.getBaseNoteDao().insert(noteOf("Deuxième", "Autre"))
                database.getBaseNoteDao().delete(second)
            }
            database.close()
        }
        val before = HashMap<String, List<String>>()
        raw { db ->
            for (table in listOf("SyncDevice", "SyncNoteBase", "PendingAttachment")) {
                db.execSQL("DROP TABLE `$table`")
            }
            db.execSQL("PRAGMA user_version = 14")
            tracked.forEach { before[it] = db.rows(it) }
        }

        val database = openAsTheApp()
        runBlocking {
            assertEquals(emptyList<SyncDevice>(), database.getSyncDao().getDevices())
            assertEquals(
                emptyList<PendingAttachment>(),
                database.getSyncDao().getPendingAttachments(),
            )
            database.getSyncDao().putDevice(SyncDevice("device0000000000", "base", 3, 4, 5, null))
            database
                .getSyncDao()
                .putNoteBase(SyncNoteBase("device0000000000", "note000000000000", "{}"))
            assertNotNull(database.getSyncDao().getDevice("device0000000000"))
        }
        database.close()
        raw { db ->
            assertEquals(16, db.version)
            tracked.forEach { assertEquals(it, before[it], db.rows(it)) }
            // Run again: what is there is kept
            db.execSQL("PRAGMA user_version = 14")
        }
        val again = openAsTheApp()
        runBlocking {
            assertEquals(1, again.getSyncDao().getDevices().size)
            assertEquals(
                "{}",
                again.getSyncDao().getNoteBase("device0000000000", "note000000000000"),
            )
            assertTrue(again.getBaseNoteDao().getAll().any { it.title == "Première" })
        }
    }

    private fun noteOf(title: String, body: String) =
        com.klaver.notes.data.model.BaseNote(
            id = 0,
            type = com.klaver.notes.data.model.Type.NOTE,
            folder = com.klaver.notes.data.model.Folder.NOTES,
            color = com.klaver.notes.data.model.BaseNote.COLOR_DEFAULT,
            title = title,
            pinned = false,
            timestamp = 1,
            modifiedTimestamp = 2,
            labels = listOf("Travail"),
            body = body,
            spans = emptyList(),
            items = emptyList(),
            images = emptyList(),
            files = emptyList(),
            audios = emptyList(),
            reminders = emptyList(),
            viewMode = com.klaver.notes.data.model.NoteViewMode.EDIT,
            isPinnedToStatus = false,
            hidden = false,
        )
}
