package com.klaver.notes.utils.backup

import android.app.Application
import android.os.Environment
import androidx.core.net.toUri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.ImportSource
import com.klaver.notes.data.imports.NotesImporter
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.TemporaryFiles
import com.klaver.notes.utils.extractEntryNoLinks
import com.klaver.notes.utils.getBackupDir
import com.klaver.notes.utils.getCurrentAudioDirectory
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.getExternalBackupsDirectory
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.spyk
import io.mockk.unmockkAll
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/**
 * The app killed at each step of a restore of a backup and of an import of a Google Keep Takeout
 * (the user leaves the app during a long restore, the system kills it), then the same restore or
 * import done again, as a user does. The kill is an [Error] thrown at the step: no code of the app
 * catches it. The cleanups that only run when the operation ends (its `finally`) are skipped after
 * the kill, as when the process dies.
 *
 * After the second run:
 * - the notes the app had are all there, unchanged, with their files;
 * - every note of the backup or of the Takeout is there once, with the contents of its photos;
 * - no note has a file missing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class RestoreImportKilledTest {

    private class ProcessKilled : Error("process killed")

    private lateinit var application: Application
    private lateinit var database: NotesDatabase
    private lateinit var workDir: File

    /** The step at which the app is killed, -1 never. */
    private var killAt = -1
    private var steps = 0
    private var killed = false

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        application = ApplicationProvider.getApplicationContext()
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(application)
            .edit()
            .clear()
            .commit()
        NotesPreferences.clearInstance()
        NotesDatabase.clearInstance()
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        database = openDatabase()
        workDir = File(application.cacheDir, "killed").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        unmockkAll()
        database.close()
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        application.deleteDatabase(NotesDatabase.DATABASE_NAME)
        application.getExternalBackupsDirectory().listFiles()?.forEach { it.deleteRecursively() }
        clearAttachments()
        workDir.deleteRecursively()
    }

    private fun openDatabase() =
        Room.databaseBuilder(application, NotesDatabase::class.java, NotesDatabase.DATABASE_NAME)
            .allowMainThreadQueries()
            .build()
            .also { NotesDatabase.postInstance(it) }

    private fun clearAttachments() =
        listOf(
                application.getCurrentImagesDirectory(),
                application.getCurrentFilesDirectory(),
                application.getCurrentAudioDirectory(),
            )
            .forEach { folder -> folder.listFiles()?.forEach { it.delete() } }

    private fun step() {
        if (killAt >= 0 && steps++ == killAt) {
            killed = true
            throw ProcessKilled()
        }
    }

    private fun image(content: String): FileAttachment {
        val name = "${UUID.randomUUID()}.jpg"
        File(application.getCurrentImagesDirectory(), name).writeText(content)
        return FileAttachment(name, "$content.jpg", "image/jpeg")
    }

    private fun note(
        title: String,
        body: String = "",
        type: Type = Type.NOTE,
        folder: Folder = Folder.NOTES,
        items: List<ListItem> = listOf(),
        labels: List<String> = listOf(),
        images: List<FileAttachment> = listOf(),
    ) =
        BaseNote(
            0,
            type,
            folder,
            BaseNote.COLOR_DEFAULT,
            title,
            false,
            1_000,
            2_000,
            labels,
            body,
            listOf(),
            items,
            images,
            listOf(),
            listOf(),
            listOf(),
            NoteViewMode.EDIT,
            false,
        )

    /** A note as the user sees it: its photos by their contents. */
    private fun BaseNote.seen(): String {
        val photos = images.map {
            File(application.getCurrentImagesDirectory(), it.localName)
                .takeIf { file -> file.isFile }
                ?.readText() ?: "MISSING"
        }
        return "$type $folder '$title' '$body' ${items.map { it.body to it.checked }} $labels $photos"
    }

    private fun seenNotes() = database.getBaseNoteDao().getAll().map { it.seen() }.sorted()

    /** The files of photos no note has: left by the kill, only space lost (not checked). */
    private fun orphanPhotos(): Int {
        val referenced =
            database.getBaseNoteDao().getAll().flatMap { note -> note.images.map { it.localName } }
        return application.getCurrentImagesDirectory().list()!!.count { it !in referenced }
    }

    private fun theNotesOfTheApp() = runBlocking {
        database
            .getBaseNoteDao()
            .insert(
                listOf(
                    note("Courses", "Lait"),
                    note("Plage", images = listOf(image("photo of the beach"))),
                )
            )
    }

    private fun backup(): File {
        runBlocking {
            database
                .getBaseNoteDao()
                .insert(
                    listOf(
                        note("Facture", images = listOf(image("photo of the invoice"))),
                        note(""),
                        note("", images = listOf(image("photo of the car"))),
                        note(
                            "Valise",
                            type = Type.LIST,
                            folder = Folder.ARCHIVED,
                            items =
                                listOf(
                                    ListItem("Pull", true, false, 0, mutableListOf()),
                                    ListItem("Passeport", false, false, 1, mutableListOf()),
                                ),
                            labels = listOf("Voyage"),
                        ),
                        note(
                            "Idée",
                            "À écrire",
                            folder = Folder.DELETED,
                            images =
                                listOf(image("photo of the whiteboard"), image("photo of a plan")),
                        ),
                    )
                )
        }
        val zip = File(workDir, "backup.zip")
        runBlocking { application.exportAsZip(zip.toUri(), password = "") }
        database.clearAllTables()
        clearAttachments()
        return zip
    }

    private fun restore(zip: File) = runBlocking {
        application.importZip(zip.toUri(), application.getBackupDir(), "", checkDuplicates = true)
    }

    @Test
    fun `a restore killed at any step, then done again, gives every note once`() {
        val zip = backup()
        theNotesOfTheApp()
        val app = seenNotes()
        restore(zip)
        val expected = seenNotes()
        assertTrue("the backup is not restored", expected.size == app.size + 5)
        val total = 30
        for (kill in 0 until total) {
            unmockkAll()
            database.close()
            application.deleteDatabase(NotesDatabase.DATABASE_NAME)
            clearAttachments()
            database = openDatabase()
            theNotesOfTheApp()
            killAt = kill
            steps = 0
            killed = false
            mockkStatic("com.klaver.notes.utils.SafeFilesKt")
            every {
                any<net.lingala.zip4j.ZipFile>().extractEntryNoLinks(any(), any(), any())
            } answers
                {
                    step()
                    callOriginal()
                }
            mockkStatic("com.klaver.notes.utils.backup.ImportExtensionsKt")
            // Killed: the end of the restore never runs
            coEvery {
                any<android.content.ContextWrapper>().deleteUnreferencedAttachments(any(), any())
            } answers { if (killed) Unit else callOriginal() }
            val killedDatabase = spyk(database)
            every { killedDatabase.getCommonDao() } answers
                {
                    step()
                    callOriginal()
                }
            NotesDatabase.postInstance(killedDatabase)

            runCatching { restore(zip) }
                .exceptionOrNull()
                ?.let { if (it !is ProcessKilled) throw AssertionError("not killed: $it", it) }
            if (!killed) {
                // Every step done: the database and the 4 photos extracted, the notes written
                assertTrue("steps of a restore: $kill", kill >= 6)
                assertEquals(expected, seenNotes())
                break
            }
            unmockkAll()
            // The app started again: its database opened again
            database.close()
            database = openDatabase()
            killAt = -1
            restore(zip)

            assertEquals("killed at step $kill", expected, seenNotes())
            println("restore killed at step $kill: ${orphanPhotos()} photos without a note")
        }
    }

    private fun keepNote(
        title: String,
        text: String,
        photo: String? = null,
        archived: Boolean = false,
        labels: List<String> = listOf(),
    ) =
        JSONObject()
            .put("color", "DEFAULT")
            .put("isTrashed", false)
            .put("isPinned", false)
            .put("isArchived", archived)
            .put("textContent", text)
            .put("title", title)
            .put("userEditedTimestampUsec", 1_000_000)
            .put("createdTimestampUsec", 1_000_000)
            .put(
                "labels",
                JSONArray().apply { labels.forEach { put(JSONObject().put("name", it)) } },
            )
            .apply {
                if (photo != null) {
                    put(
                        "attachments",
                        JSONArray()
                            .put(JSONObject().put("filePath", photo).put("mimetype", "image/jpeg")),
                    )
                }
            }
            .toString()
            .toByteArray()

    private fun takeout(): File {
        val zip = File(workDir, "takeout.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            listOf(
                    "Takeout/Keep/1.json" to keepNote("", "", "car.jpg"),
                    "Takeout/Keep/2.json" to keepNote("Facture", "", "invoice.jpg"),
                    "Takeout/Keep/3.json" to
                        keepNote("Courses", "Lait", labels = listOf("Maison", "Achats")),
                    "Takeout/Keep/4.json" to keepNote("Idée", "À écrire", archived = true),
                    "Takeout/Keep/5.json" to
                        keepNote("", "", "plan.jpg", labels = listOf("Maison")),
                    "Takeout/Keep/car.jpg" to "photo of the car".toByteArray(),
                    "Takeout/Keep/invoice.jpg" to "photo of the invoice".toByteArray(),
                    "Takeout/Keep/plan.jpg" to "photo of a plan".toByteArray(),
                )
                .forEach { (name, bytes) ->
                    out.putNextEntry(ZipEntry(name))
                    out.write(bytes)
                    out.closeEntry()
                }
        }
        return zip
    }

    private fun import(zip: File, into: NotesDatabase) = runBlocking {
        NotesImporter(application, into).import(zip.toUri(), ImportSource.GOOGLE_KEEP)
    }

    @Test
    fun `an import killed at any step, then done again, gives every note once`() {
        val zip = takeout()
        theNotesOfTheApp()
        import(zip, database)
        val expected = seenNotes()
        val expectedLabels = runBlocking { database.getLabelDao().getArrayOfAll() }.toSet()
        assertEquals("the Takeout is not imported", 7, expected.size)
        val total = 30
        for (kill in 0 until total) {
            unmockkAll()
            database.close()
            application.deleteDatabase(NotesDatabase.DATABASE_NAME)
            clearAttachments()
            database = openDatabase()
            theNotesOfTheApp()
            killAt = kill
            steps = 0
            killed = false
            mockkStatic("com.klaver.notes.utils.backup.ImportExtensionsKt")
            // Each attachment copied: through a temporary file of its own
            mockkObject(TemporaryFiles)
            every { TemporaryFiles.create(any(), any()) } answers
                {
                    step()
                    callOriginal()
                }
            // Killed: the end of the import never runs
            coEvery {
                any<android.content.ContextWrapper>().deleteUnreferencedAttachments(any(), any())
            } answers { if (killed) Unit else callOriginal() }
            // Each note written, then the labels: the calls go to the real DAOs
            val realDao = database.getBaseNoteDao()
            val dao = spyk(realDao)
            coEvery { dao.insert(any<BaseNote>()) } coAnswers
                {
                    step()
                    realDao.insert(firstArg<BaseNote>())
                }
            val realLabelDao = database.getLabelDao()
            val labelDao = spyk(realLabelDao)
            coEvery { labelDao.getMaxOrder() } coAnswers { realLabelDao.getMaxOrder() }
            coEvery { labelDao.insert(any<List<Label>>()) } coAnswers
                {
                    step()
                    realLabelDao.insert(firstArg<List<Label>>())
                }
            val killedDatabase = spyk(database)
            every { killedDatabase.getBaseNoteDao() } returns dao
            every { killedDatabase.getLabelDao() } returns labelDao

            runCatching { import(zip, killedDatabase) }
                .exceptionOrNull()
                ?.let { if (it !is ProcessKilled) throw AssertionError("not killed: $it", it) }
            if (!killed) {
                // Every step done: 3 photos, 5 notes, the labels
                assertTrue("steps of an import: $kill, counted $steps", kill >= 9)
                assertEquals(expected, seenNotes())
                break
            }
            unmockkAll()
            database.close()
            database = openDatabase()
            killAt = -1
            import(zip, database)

            assertEquals("killed at step $kill", expected, seenNotes())
            assertEquals(
                "labels, killed at step $kill",
                expectedLabels,
                runBlocking { database.getLabelDao().getArrayOfAll() }.toSet(),
            )
            println("import killed at step $kill: ${orphanPhotos()} photos without a note")
        }
    }
}
