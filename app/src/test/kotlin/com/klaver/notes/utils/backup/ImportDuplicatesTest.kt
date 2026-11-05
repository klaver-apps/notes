package com.klaver.notes.utils.backup

import android.app.Application
import android.database.sqlite.SQLiteFullException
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
import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.SpanRepresentation
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.model.createNoteUrl
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.getBackupDir
import com.klaver.notes.utils.getCurrentAudioDirectory
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.getExternalBackupsDirectory
import io.mockk.every
import io.mockk.spyk
import io.mockk.unmockkAll
import java.io.File
import java.util.Date
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/** First seed and number of seeds (raised by the long runs, never committed). */
const val ID_FIRST = 40_000
const val ID_SEEDS = 12

/** Seeds of the fuzz of the check for duplicates (BUG-10-02), as above. */
const val DD_FIRST = 41_000
const val DD_SEEDS = 24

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
        unmockkAll()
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

    // BUG-10-02: the choices of the check, then its fuzz. BUG-10-05: the files of the notes
    // skipped.

    private fun imageNamed(originalName: String, content: String): FileAttachment {
        val name = "${java.util.UUID.randomUUID()}.jpg"
        File(application.getCurrentImagesDirectory(), name).writeText(content)
        return FileAttachment(name, originalName, "image/jpeg")
    }

    /** The files in the folder of the images. */
    private fun imageFiles() = application.getCurrentImagesDirectory()!!.list()!!.sorted()

    /** The files of the images the notes have. */
    private fun referencedImages() =
        database
            .getBaseNoteDao()
            .getAll()
            .flatMap { note -> note.images.map { it.localName } }
            .sorted()

    /**
     * Two notes the same in the backup itself are both restored in an app that has none of them:
     * they are compared to the notes of the app before the restore, never to each other. Restored
     * again, nothing is added. In an app that has one of them, the other one is restored.
     */
    @Test
    fun `two notes the same in the backup are both restored, and only once`() {
        fun twins() =
            listOf(
                note(title = "Twin", body = "same", images = listOf(image("photo"))),
                note(title = "Twin", body = "same", images = listOf(image("photo"))),
            )
        val zip = backup(twins(), "twins.zip")

        restore(zip, checkDuplicates = true)
        assertEquals("restored in an empty app", 2, database.getBaseNoteDao().count())
        restore(zip, checkDuplicates = true)
        assertEquals("restored again", 2, database.getBaseNoteDao().count())

        database.clearAllTables()
        clearAttachments()
        runBlocking {
            database
                .getBaseNoteDao()
                .insert(note(title = "Twin", body = "same", images = listOf(image("photo"))))
        }
        restore(zip, checkDuplicates = true)
        assertEquals("restored where one of them is", 2, database.getBaseNoteDao().count())
        assertEquals("files without note", referencedImages(), imageFiles())
    }

    /**
     * A note whose photo has the same name and the same size as the photo of a note of the app, but
     * not the same contents, is not a duplicate: the attachments are compared by their contents.
     */
    @Test
    fun `a note whose photo differs only by its contents is restored`() {
        val zip =
            backup(
                listOf(note(title = "Car", images = listOf(imageNamed("IMG_1.jpg", "AAAA")))),
                "photo.zip",
            )
        runBlocking {
            database
                .getBaseNoteDao()
                .insert(note(title = "Car", images = listOf(imageNamed("IMG_1.jpg", "AAAB"))))
        }

        restore(zip, checkDuplicates = true)

        assertEquals(
            listOf("AAAA", "AAAB"),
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
     * A note with a link to another note is a duplicate of itself restored before: the link then
     * points to the id of the note restored, not to the id of the backup.
     */
    @Test
    fun `a note with a link to another note is not restored twice`() {
        val dao = database.getBaseNoteDao()
        val target = runBlocking { dao.insert(note(title = "Target")) }
        runBlocking {
            dao.insert(
                note(title = "Link", body = "see target")
                    .copy(
                        spans =
                            listOf(
                                SpanRepresentation(
                                    4,
                                    10,
                                    link = true,
                                    linkData = target.createNoteUrl(Type.NOTE),
                                )
                            )
                    )
            )
        }
        val zip = backup(listOf(), "link.zip")
        // The notes restored get other ids than in the backup
        runBlocking { dao.insert(note(title = "Other")) }
        restore(zip, checkDuplicates = false)
        val once = dao.getAll().map { it.title to it.spans.map { span -> span.linkData } }
        assertEquals(
            "link remapped",
            false,
            once.any { it.second.firstOrNull() == target.createNoteUrl(Type.NOTE) },
        )

        restore(zip, checkDuplicates = true)

        assertEquals(3, dao.count())
        assertEquals(once, dao.getAll().map { it.title to it.spans.map { span -> span.linkData } })
    }

    /**
     * BUG-10-05: the attachments of a restore are extracted before the check for duplicates. Those
     * of the notes skipped stayed in the folders of the app, without a note, for ever: each restore
     * of a backup already restored copied all of its photos again.
     */
    @Test
    fun `a backup restored again leaves no copy of its files`() {
        val zip =
            backup(
                listOf(
                    note(images = listOf(image("car"))),
                    note(images = listOf(image("invoice"))),
                ),
                "files.zip",
            )
        restore(zip, checkDuplicates = false)
        val once = imageFiles()

        restore(zip, checkDuplicates = true)

        assertEquals("files of the notes skipped left", once, imageFiles())
        assertEquals(referencedImages(), imageFiles())
    }

    /**
     * BUG-10-05, the same after a restore that fails once the attachments are extracted (storage
     * full while the notes are written): nothing restored, and no file left.
     */
    @Test
    fun `a restore that fails leaves no file of the backup`() {
        val zip = backup(listOf(note(images = listOf(image("car")))), "failing.zip")
        runBlocking { database.getBaseNoteDao().insert(note(images = listOf(image("kept")))) }
        val before = imageFiles()
        val failing = spyk(database)
        every { failing.getCommonDao() } throws SQLiteFullException("database or disk is full")
        NotesDatabase.postInstance(failing)

        val error = runCatching { restore(zip, checkDuplicates = true) }.exceptionOrNull()

        assertNotNull("the restore fails", error)
        assertEquals("files left by a restore that failed", before, imageFiles())
        assertEquals(1, database.getBaseNoteDao().count())
    }

    /**
     * BUG-10-02 and 10-05 at an import: a Keep Takeout imported again adds no note, and leaves no
     * copy of its photos.
     */
    @Test
    fun `a Keep Takeout imported again adds nothing and leaves no file`() {
        fun keepNote(title: String, photo: String) =
            JSONObject()
                .put("color", "DEFAULT")
                .put("isTrashed", false)
                .put("isPinned", false)
                .put("isArchived", false)
                .put("textContent", "")
                .put("title", title)
                .put("userEditedTimestampUsec", 1_000_000)
                .put("createdTimestampUsec", 1_000_000)
                .put(
                    "attachments",
                    JSONArray()
                        .put(JSONObject().put("filePath", photo).put("mimetype", "image/jpeg")),
                )
                .toString()
                .toByteArray()
        val zip = File(workDir, "takeout-again.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            listOf(
                    "Takeout/Keep/1.json" to keepNote("", "car.jpg"),
                    "Takeout/Keep/2.json" to keepNote("", "invoice.jpg"),
                    "Takeout/Keep/3.json" to keepNote("Twin", "twin.jpg"),
                    "Takeout/Keep/4.json" to keepNote("Twin", "twin.jpg"),
                    "Takeout/Keep/car.jpg" to "photo of the car".toByteArray(),
                    "Takeout/Keep/invoice.jpg" to "photo of the invoice".toByteArray(),
                    "Takeout/Keep/twin.jpg" to "photo of the twins".toByteArray(),
                )
                .forEach { (name, bytes) ->
                    out.putNextEntry(ZipEntry(name))
                    out.write(bytes)
                    out.closeEntry()
                }
        }
        val importer = NotesImporter(application, database)

        runBlocking { importer.import(zip.toUri(), ImportSource.GOOGLE_KEEP) }
        val once = database.getBaseNoteDao().getAll().map { it.title to it.images.size }
        val filesOnce = imageFiles()
        runBlocking { importer.import(zip.toUri(), ImportSource.GOOGLE_KEEP) }

        assertEquals("notes of the first import", 4, once.size)
        assertEquals(
            "imported again",
            once.sortedBy { it.toString() },
            database
                .getBaseNoteDao()
                .getAll()
                .map { it.title to it.images.size }
                .sortedBy { it.toString() },
        )
        assertEquals("copies of the photos left", filesOnce, imageFiles())
    }

    /** A note described by its contents: [materialize] writes new files, as a restore does. */
    private data class Spec(
        val type: Type,
        val title: String,
        val body: String,
        val bold: Boolean,
        val items: List<Pair<String, Boolean>>,
        val folder: Folder,
        val color: String,
        val labels: List<String>,
        val pinned: Boolean,
        val images: List<Pair<String, String>>,
        val reminder: Long?,
    )

    private fun Spec.materialize(): BaseNote =
        note(
                title = title,
                body = body,
                type = type,
                items =
                    items.mapIndexed { index, (body, checked) ->
                        ListItem(body, checked, false, index, mutableListOf())
                    },
                folder = folder,
                color = color,
                labels = labels,
                images = images.map { (name, content) -> imageNamed(name, content) },
                pinned = pinned,
            )
            .copy(
                spans =
                    if (bold && body.isNotEmpty()) listOf(SpanRepresentation(0, 1, bold = true))
                    else listOf(),
                reminders = listOfNotNull(reminder?.let { Reminder(0, Date(it), null) }),
            )

    /** All that the check compares, the images by their names and contents. */
    private fun BaseNote.contents(): String {
        val images = images.map {
            it.originalName to
                (File(application.getCurrentImagesDirectory(), it.localName)
                    .takeIf { file -> file.exists() }
                    ?.readText() ?: "missing")
        }
        return listOf(
                type,
                title,
                body,
                spans.map { listOf(it.start, it.end, it.bold) },
                items.map { it.body to it.checked },
                folder,
                color,
                labels.sorted(),
                pinned,
                images,
                reminders.map { it.dateTime.time },
            )
            .toString()
    }

    private val ddTitles = listOf("", "", "Courses")
    private val ddBodies = listOf("", "", "Lait", "Lait\n\n", "lait")
    private val ddContents = listOf("AAAA", "AAAB", "BBBBBBBB", "BBBBBBBC")

    /** Other contents of the same size. */
    private fun sibling(content: String) =
        content.dropLast(1) + (if (content.last() == 'A' || content.last() == 'B') "C" else "B")

    private val ddNames = listOf("photo.jpg", "IMG_1.jpg")
    private val ddReminder = 4_102_444_800_000L

    private fun randomSpec(random: Random): Spec {
        val list = random.nextInt(4) == 0
        return Spec(
            type = if (list) Type.LIST else Type.NOTE,
            title = ddTitles.random(random),
            body = if (list) "" else ddBodies.random(random),
            bold = random.nextInt(4) == 0,
            items =
                if (list) List(random.nextInt(0, 3)) { "item $it" to random.nextBoolean() }
                else listOf(),
            folder = if (random.nextInt(4) == 0) Folder.entries.random(random) else Folder.NOTES,
            color = if (random.nextInt(4) == 0) "#FFAA00" else BaseNote.COLOR_DEFAULT,
            labels = if (random.nextInt(4) == 0) listOf("L${random.nextInt(2)}") else listOf(),
            pinned = random.nextInt(5) == 0,
            images =
                List(random.nextInt(0, 3)) { ddNames.random(random) to ddContents.random(random) },
            reminder = if (random.nextInt(6) == 0) ddReminder else null,
        )
    }

    /** [spec] with one thing changed: a note almost the same, never a duplicate. */
    private fun nearlySame(spec: Spec, random: Random): Spec =
        when (random.nextInt(13)) {
            0 -> spec.copy(title = spec.title + "!")
            1 -> spec.copy(body = spec.body + "\n", type = Type.NOTE, items = listOf())
            2 -> spec.copy(bold = !spec.bold, body = spec.body.ifEmpty { "x" })
            3 ->
                spec.copy(
                    type = Type.LIST,
                    body = "",
                    items =
                        (spec.items.ifEmpty { listOf("item 0" to false) }).mapIndexed {
                            index,
                            (body, checked) ->
                            body to (if (index == 0) !checked else checked)
                        },
                )
            4 -> spec.copy(folder = Folder.entries.first { it != spec.folder })
            5 ->
                spec.copy(
                    color = if (spec.color == "#FFAA00") BaseNote.COLOR_DEFAULT else "#FFAA00"
                )
            6 -> spec.copy(labels = spec.labels + "L9")
            7 -> spec.copy(pinned = !spec.pinned)
            8,
            11,
            12 ->
                // Same name, same size, other contents: the hardest to tell
                if (spec.images.isEmpty()) spec.copy(title = spec.title + "?")
                else {
                    val index = random.nextInt(spec.images.size)
                    spec.copy(
                        images =
                            spec.images.mapIndexed { i, (name, content) ->
                                name to (if (i == index) sibling(content) else content)
                            }
                    )
                }
            9 -> spec.copy(images = spec.images + ("IMG_1.jpg" to "AAAA"))
            else -> spec.copy(reminder = if (spec.reminder == null) ddReminder else null)
        }

    /**
     * Fuzz of the check (BUG-10-02, BUG-10-05): a random backup (notes repeated, notes nearly the
     * same), restored with the check in an app that already has some of its notes (exact copies,
     * once or twice), notes nearly the same and others. Then, for each contents, the app has as
     * many notes as it had before or as the backup has, the larger: no note of the backup is lost
     * (a note nearly the same is never a duplicate, nor a note the same as one just restored), and
     * a copy already in the app is not added again. No file of the images is left without a note.
     */
    @Test
    fun `fuzz, a restore with the check loses no note and adds no copy`() {
        val failures = mutableListOf<String>()
        for (seed in DD_FIRST until DD_FIRST + DD_SEEDS) {
            val random = Random(seed)
            val backupSpecs = mutableListOf<Spec>()
            repeat(random.nextInt(1, 9)) {
                backupSpecs +=
                    when {
                        backupSpecs.isNotEmpty() && random.nextInt(4) == 0 ->
                            backupSpecs.random(random)
                        backupSpecs.isNotEmpty() && random.nextInt(3) == 0 ->
                            nearlySame(backupSpecs.random(random), random)
                        else -> randomSpec(random)
                    }
            }
            val appSpecs = mutableListOf<Spec>()
            backupSpecs.distinct().forEach { spec ->
                when (random.nextInt(6)) {
                    0 -> appSpecs += spec
                    1 -> appSpecs += listOf(spec, spec)
                    2,
                    3 -> appSpecs += nearlySame(spec, random)
                    else -> {}
                }
            }
            repeat(random.nextInt(0, 3)) { appSpecs += randomSpec(random) }
            appSpecs.shuffle(random)

            val backupNotes = backupSpecs.map { it.materialize() }
            val backupContents = backupNotes.map { it.contents() }
            val zip = backup(backupNotes, "fuzz$seed.zip")
            val appNotes = appSpecs.map { it.materialize() }
            val appContents = appNotes.map { it.contents() }
            runBlocking { appNotes.forEach { database.getBaseNoteDao().insert(it) } }

            restore(zip, checkDuplicates = true)

            val after = database.getBaseNoteDao().getAll().map { it.contents() }
            val expected =
                (backupContents + appContents).distinct().flatMap { contents ->
                    List(
                        maxOf(
                            backupContents.count { it == contents },
                            appContents.count { it == contents },
                        )
                    ) {
                        contents
                    }
                }
            if (after.sorted() != expected.sorted()) {
                val lost = expected.toMutableList().apply { after.forEach { remove(it) } }
                val added = after.toMutableList().apply { expected.forEach { remove(it) } }
                failures += "seed $seed: lost $lost, added $added"
            }
            if (imageFiles() != referencedImages()) {
                failures +=
                    "seed $seed: files without note ${imageFiles() - referencedImages().toSet()}"
            }
            database.clearAllTables()
            clearAttachments()
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }
}
