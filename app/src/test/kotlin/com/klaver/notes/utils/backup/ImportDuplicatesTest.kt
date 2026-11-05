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
import com.klaver.notes.data.model.Audio
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.getBackupDir
import com.klaver.notes.utils.getCurrentAudioDirectory
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.getExternalBackupsDirectory
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/** First seed and number of seeds (raised by the long runs, never committed). */
const val ID_FIRST = 40_000
const val ID_SEEDS = 12

/**
 * "Check for duplicates" when a backup is restored (ticked by default in the dialog), and every
 * import of notes (Keep, Evernote, Quillpad, JSON, text: always on), skip a note "with the same
 * title and the same content" as one already in the app.
 *
 * Properties, new angles on the restore:
 * - equivalence: in an empty app, there is nothing to be a duplicate of, so restoring with the
 *   check gives the same notes as restoring without it;
 * - idempotence: restoring the same backup a second time, with the check, adds nothing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class ImportDuplicatesTest {

    private lateinit var application: Application
    private lateinit var database: NotesDatabase
    private lateinit var workDir: File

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
        database =
            Room.databaseBuilder(
                    application,
                    NotesDatabase::class.java,
                    NotesDatabase.DATABASE_NAME,
                )
                .allowMainThreadQueries()
                .build()
                .also { NotesDatabase.postInstance(it) }
        workDir = File(application.cacheDir, "import-duplicates").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        application.deleteDatabase(NotesDatabase.DATABASE_NAME)
        application.getExternalBackupsDirectory().listFiles()?.forEach { it.deleteRecursively() }
        clearAttachments()
        workDir.deleteRecursively()
    }

    private fun clearAttachments() =
        listOfNotNull(
                application.getCurrentImagesDirectory(),
                application.getCurrentFilesDirectory(),
                application.getCurrentAudioDirectory(),
            )
            .forEach { folder -> folder.listFiles()?.forEach { it.delete() } }

    private fun image(content: String): FileAttachment {
        val name = "${java.util.UUID.randomUUID()}.jpg"
        File(application.getCurrentImagesDirectory(), name).writeText(content)
        return FileAttachment(name, "$content.jpg", "image/jpeg")
    }

    private fun note(
        title: String = "",
        body: String = "",
        type: Type = Type.NOTE,
        items: List<ListItem> = listOf(),
        folder: Folder = Folder.NOTES,
        color: String = BaseNote.COLOR_DEFAULT,
        labels: List<String> = listOf(),
        images: List<FileAttachment> = listOf(),
        audios: List<Audio> = listOf(),
        pinned: Boolean = false,
    ) =
        BaseNote(
            id = 0,
            type = type,
            folder = folder,
            color = color,
            title = title,
            pinned = pinned,
            timestamp = 1_000,
            modifiedTimestamp = 2_000,
            labels = labels,
            body = body,
            spans = listOf(),
            items = items,
            images = images,
            files = listOf(),
            audios = audios,
            reminders = listOf(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    /** A note as compared after a restore: its images by contents, not by name. */
    private fun BaseNote.comparable(): String {
        val images = images.map {
            File(application.getCurrentImagesDirectory(), it.localName)
                .takeIf { file -> file.exists() }
                ?.readText() ?: "missing"
        }
        val audios = audios.map {
            File(application.getCurrentAudioDirectory(), it.name)
                .takeIf { file -> file.exists() }
                ?.readText() ?: "missing"
        }
        return "${type} '$title' '$body' ${items.map { it.body to it.checked }} $folder $color " +
            "$labels pinned $pinned images $images audios $audios"
    }

    private fun comparableNotes() =
        database.getBaseNoteDao().getAll().map { it.comparable() }.sorted()

    /** The notes [notes] (their files written) backed up, then everything deleted: the backup. */
    private fun backup(notes: List<BaseNote>, name: String): File {
        runBlocking { notes.forEach { database.getBaseNoteDao().insert(it) } }
        val zip = File(workDir, name)
        runBlocking { application.exportAsZip(zip.toUri(), password = "") }
        database.clearAllTables()
        clearAttachments()
        return zip
    }

    private fun restore(zip: File, checkDuplicates: Boolean) = runBlocking {
        application.importZip(zip.toUri(), application.getBackupDir(), "", checkDuplicates)
    }

    /**
     * BUG-10-02: notes made of a photo (or a recording) only have no title and no text: all of them
     * are "duplicates" of the first one. Restored with "Check for duplicates" (ticked by default),
     * in an empty app, only the first one comes back: the others, and their photos, are lost.
     */
    @Ignore(
        "BUG-10-02: notes of a photo only are taken for duplicates of each other at the restore"
    )
    @Test
    fun `notes of a photo only are all restored, with the check for duplicates`() {
        val notes =
            listOf(
                note(images = listOf(image("photo of the car"))),
                note(images = listOf(image("photo of the invoice"))),
                note(images = listOf(image("photo of the whiteboard")), folder = Folder.ARCHIVED),
            )
        val zip = backup(notes, "photos.zip")

        restore(zip, checkDuplicates = true)

        assertEquals(
            "restored in an empty app",
            listOf("photo of the car", "photo of the invoice", "photo of the whiteboard"),
            database
                .getBaseNoteDao()
                .getAll()
                .flatMap { note ->
                    note.images.map {
                        File(application.getCurrentImagesDirectory(), it.localName).readText()
                    }
                }
                .sorted(),
        )
    }

    /**
     * BUG-10-02, the same at the import of a Google Keep Takeout (no option there: duplicates are
     * always skipped): Keep keeps photos as notes without title nor text.
     */
    @Ignore("BUG-10-02: notes of a photo only are taken for duplicates of each other at an import")
    @Test
    fun `notes of a photo only are all imported from Keep`() {
        fun keepNote(photo: String) =
            JSONObject()
                .put("color", "DEFAULT")
                .put("isTrashed", false)
                .put("isPinned", false)
                .put("isArchived", false)
                .put("textContent", "")
                .put("title", "")
                .put("userEditedTimestampUsec", 1_000_000)
                .put("createdTimestampUsec", 1_000_000)
                .put(
                    "attachments",
                    JSONArray()
                        .put(JSONObject().put("filePath", photo).put("mimetype", "image/jpeg")),
                )
                .toString()
                .toByteArray()
        val zip = File(workDir, "takeout.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            listOf(
                    "Takeout/Keep/1.json" to keepNote("car.jpg"),
                    "Takeout/Keep/2.json" to keepNote("invoice.jpg"),
                    "Takeout/Keep/car.jpg" to "photo of the car".toByteArray(),
                    "Takeout/Keep/invoice.jpg" to "photo of the invoice".toByteArray(),
                )
                .forEach { (name, bytes) ->
                    out.putNextEntry(ZipEntry(name))
                    out.write(bytes)
                    out.closeEntry()
                }
        }

        runBlocking {
            NotesImporter(application, database).import(zip.toUri(), ImportSource.GOOGLE_KEEP)
        }

        assertEquals(
            listOf("photo of the car", "photo of the invoice"),
            database
                .getBaseNoteDao()
                .getAll()
                .flatMap { note ->
                    note.images.map {
                        File(application.getCurrentImagesDirectory(), it.localName).readText()
                    }
                }
                .sorted(),
        )
    }

    private val titles = listOf("", "", "Courses", "Facture", "Idée")
    private val bodies = listOf("", "", "Lait", "À faire\n\ndemain", "À faire\ndemain")

    private fun randomNote(random: Random, index: Int): BaseNote {
        val list = random.nextInt(4) == 0
        return note(
            title = titles.random(random),
            body = if (list) "" else bodies.random(random),
            type = if (list) Type.LIST else Type.NOTE,
            items =
                if (list)
                    List(random.nextInt(0, 3)) {
                        ListItem("item $it", random.nextBoolean(), false, it, mutableListOf())
                    }
                else listOf(),
            folder = Folder.entries.random(random),
            color = listOf(BaseNote.COLOR_DEFAULT, "#FFAA00").random(random),
            labels = if (random.nextInt(3) == 0) listOf("L${random.nextInt(2)}") else listOf(),
            images = List(random.nextInt(0, 2)) { image("image $index.$it") },
            pinned = random.nextInt(4) == 0,
        )
    }

    /**
     * Idempotence: a backup restored, then restored again with the check, adds nothing the second
     * time. Random backups whose notes share titles and texts, but not their photos, folders,
     * colors, labels or items checked.
     */
    @Test
    fun `a backup restored again with the check adds nothing`() {
        val failures = mutableListOf<String>()
        for (seed in ID_FIRST until ID_FIRST + ID_SEEDS) {
            val random = Random(seed)
            val notes = List(random.nextInt(1, 7)) { randomNote(random, it) }
            val zip = backup(notes, "random$seed.zip")

            restore(zip, checkDuplicates = false)
            val once = comparableNotes()
            restore(zip, checkDuplicates = true)

            if (comparableNotes() != once) {
                failures += "seed $seed: restored twice with the check, notes added"
            }
            database.clearAllTables()
            clearAttachments()
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }

    /**
     * Equivalence: in an empty app there is nothing to be a duplicate of, so restoring with the
     * check gives the same notes as without it. Same random backups as above.
     */
    @Ignore("BUG-10-02: in an empty app, the check for duplicates drops notes of the backup")
    @Test
    fun `in an empty app, restoring with the check equals restoring without it`() {
        val failures = mutableListOf<String>()
        for (seed in ID_FIRST until ID_FIRST + ID_SEEDS) {
            val random = Random(seed)
            val notes = List(random.nextInt(1, 7)) { randomNote(random, it) }
            val zip = backup(notes, "random$seed.zip")

            restore(zip, checkDuplicates = false)
            val withoutCheck = comparableNotes()
            database.clearAllTables()
            clearAttachments()
            restore(zip, checkDuplicates = true)
            val withCheck = comparableNotes()

            if (withCheck.toSet() != withoutCheck.toSet()) {
                failures +=
                    "seed $seed: lost " + (withoutCheck - withCheck.toSet()).joinToString(" | ")
            }
            database.clearAllTables()
            clearAttachments()
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }
}
