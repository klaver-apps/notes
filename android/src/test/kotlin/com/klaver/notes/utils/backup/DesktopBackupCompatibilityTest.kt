package com.klaver.notes.utils.backup

import android.app.Application
import android.os.Environment
import androidx.core.net.toUri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.Audio
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.Repetition
import com.klaver.notes.data.model.RepetitionTimeUnit
import com.klaver.notes.data.model.SpanRepresentation
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.model.createNoteUrl
import com.klaver.notes.data.model.getNoteIdFromUrlOrNull
import com.klaver.notes.data.model.isNoteUrl
import com.klaver.notes.data.sync.toNote
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.shared.model.Note
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.getBackupDir
import com.klaver.notes.utils.getCurrentAudioDirectory
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.getExternalBackupsDirectory
import java.io.File
import java.util.Date
import kotlinx.coroutines.runBlocking
import net.lingala.zip4j.ZipFile
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/**
 * The backups of Notes Android and of the Linux app are the same format, in both directions
 * (app-linux-synchro, sous-étape 15). Two files tie the tests of both apps together:
 * - `android/src/test/resources/backup/android-backup.zip`: the backup of [dataset] made **by this
 *   app** (`exportAsZip`); the tests of the Linux app restore it (`AndroidBackupFixtureTest`);
 * - `desktop/src/test/resources/backup/desktop-backup.zip`: the backup made **by the Linux app**
 *   once it has restored the first file; restored here, it must give [dataset] back, note for note
 *   (Android → PC → Android), each note with the identity it had in the first file.
 *
 * To make the files again after a change of the dataset or of the format (both committed):
 * ```
 * NOTES_RECORD_FIXTURES=1 ./gradlew :android:testDebugUnitTest --tests '*DesktopBackupCompatibilityTest*'
 * NOTES_RECORD_FIXTURES=1 ./gradlew :desktop:test --tests '*AndroidBackupFixtureTest*'
 * ```
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class DesktopBackupCompatibilityTest {

    private lateinit var application: Application
    private lateinit var database: NotesDatabase
    private lateinit var workDir: File

    private val recording = System.getenv("NOTES_RECORD_FIXTURES") == "1"
    private val androidBackup = File("src/test/resources/backup/android-backup.zip").absoluteFile
    private val desktopBackup =
        File("../desktop/src/test/resources/backup/desktop-backup.zip").absoluteFile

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
        workDir = File(application.cacheDir, "desktop-backup").apply { mkdirs() }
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

    private fun folders() =
        listOfNotNull(
            application.getCurrentImagesDirectory(),
            application.getCurrentFilesDirectory(),
            application.getCurrentAudioDirectory(),
        )

    private fun clearAttachments() = folders().forEach { it.listFiles()?.forEach(File::delete) }

    // --- The dataset: everything a note can hold ---

    private fun note(
        title: String,
        body: String = "",
        type: Type = Type.NOTE,
        folder: Folder = Folder.NOTES,
        color: String = BaseNote.COLOR_DEFAULT,
        pinned: Boolean = false,
        labels: List<String> = listOf(),
        spans: List<SpanRepresentation> = listOf(),
        items: List<ListItem> = listOf(),
        images: List<FileAttachment> = listOf(),
        files: List<FileAttachment> = listOf(),
        audios: List<Audio> = listOf(),
        reminders: List<Reminder> = listOf(),
        viewMode: NoteViewMode = NoteViewMode.EDIT,
        hidden: Boolean = false,
        created: Long = CREATED,
    ) =
        BaseNote(
            id = 0,
            type = type,
            folder = folder,
            color = color,
            title = title,
            pinned = pinned,
            timestamp = created,
            modifiedTimestamp = created + 3_600_000,
            labels = labels,
            body = body,
            spans = spans,
            items = items,
            images = images,
            files = files,
            audios = audios,
            reminders = reminders,
            viewMode = viewMode,
            isPinnedToStatus = false,
            hidden = hidden,
        )

    private fun item(
        body: String,
        order: Int,
        checked: Boolean = false,
        child: Boolean = false,
        checkedAt: Long? = null,
        collapsed: Boolean = false,
    ) =
        ListItem(
            body,
            checked,
            child,
            order,
            mutableListOf(),
            checkedTimestamp = checkedAt,
            collapsed = collapsed,
        )

    private fun file(folder: File?, name: String, content: ByteArray): String {
        File(folder!!, name).writeBytes(content)
        return name
    }

    /** Bytes that are not a text, always the same. */
    private fun bytes(seed: Int, size: Int) = ByteArray(size) { (it * 31 + seed * 7).toByte() }

    /** The notes of the dataset, their files written; the note the last one links to is first. */
    private fun dataset(): List<BaseNote> {
        val images = application.getCurrentImagesDirectory()
        val files = application.getCurrentFilesDirectory()
        val audios = application.getCurrentAudioDirectory()
        val formatted = "Gras, italique, chasse fixe, barré, un lien et du texte simple."
        fun span(part: String, make: (Int, Int) -> SpanRepresentation): SpanRepresentation {
            val start = formatted.indexOf(part)
            return make(start, start + part.length)
        }
        return listOf(
            note(
                "Mise en forme",
                formatted,
                color = "#FAAFA9",
                pinned = true,
                labels = listOf("Travail", "Maison/Jardin"),
                spans =
                    listOf(
                        span("Gras") { s, e -> SpanRepresentation(s, e, bold = true) },
                        span("italique") { s, e -> SpanRepresentation(s, e, italic = true) },
                        span("chasse fixe") { s, e -> SpanRepresentation(s, e, monospace = true) },
                        span("barré") { s, e -> SpanRepresentation(s, e, strikethrough = true) },
                        span("un lien") { s, e ->
                            SpanRepresentation(
                                s,
                                e,
                                link = true,
                                linkData = "https://example.org/a?b=c",
                            )
                        },
                    ),
            ),
            note(
                "Liste à sous-tâches",
                type = Type.LIST,
                labels = listOf("Courses \"bio\""),
                // As the editor saves it: the checked task after the others, its order telling
                // its place, and orders that do not start at 0
                items =
                    listOf(
                        item("Fruits", 1, collapsed = true),
                        item("Pommes", 2, child = true),
                        item("Poires", 3, checked = true, child = true, checkedAt = CREATED + 5),
                        item("Pain", 5),
                        item("Lait", 4, checked = true, checkedAt = CREATED + 9),
                    ),
            ),
            note("Archivée", "Une note archivée", folder = Folder.ARCHIVED, color = "#D3E4EC"),
            note("À la corbeille", "Une note supprimée", folder = Folder.DELETED),
            note("Masquée", "Un secret", hidden = true, labels = listOf("Travail")),
            note(
                "Masquée et archivée",
                type = Type.LIST,
                folder = Folder.ARCHIVED,
                hidden = true,
                items = listOf(item("Code du portail", 0)),
            ),
            note(
                "Pièces jointes",
                "Une image, un fichier, un enregistrement",
                images =
                    listOf(
                        FileAttachment(
                            file(images, "0a0a0a0a-1111-4111-8111-000000000001.png", bytes(1, 700)),
                            "Plage (été).png",
                            "image/png",
                        ),
                        FileAttachment(
                            file(
                                images,
                                "0a0a0a0a-1111-4111-8111-000000000002.jpg",
                                bytes(2, 70_000),
                            ),
                            "photo.jpg",
                            "image/jpeg",
                        ),
                    ),
                files =
                    listOf(
                        FileAttachment(
                            file(
                                files,
                                "0a0a0a0a-1111-4111-8111-000000000003.pdf",
                                bytes(3, 4_096),
                            ),
                            "Facture n°12.pdf",
                            "application/pdf",
                        )
                    ),
                audios =
                    listOf(
                        Audio(
                            file(
                                audios,
                                "0a0a0a0a-1111-4111-8111-000000000004.m4a",
                                bytes(4, 9_000),
                            ),
                            12_345,
                            CREATED + 77,
                        )
                    ),
            ),
            note(
                "Rappels",
                "Avec des rappels",
                reminders =
                    listOf(
                        Reminder(0, Date(CREATED + 86_400_000), null),
                        Reminder(
                            1,
                            Date(CREATED + 2 * 86_400_000),
                            Repetition(2, RepetitionTimeUnit.WEEKS),
                        ),
                        Reminder(
                            2,
                            Date(CREATED + 3 * 86_400_000),
                            Repetition(
                                1,
                                RepetitionTimeUnit.MONTHS,
                                occurrence = -1,
                                dayOfWeek = 6,
                            ),
                        ),
                    ),
            ),
            note(
                "Écritures 日本語 العربية 😀",
                "Ligne 1\n\tTabulation\nEmoji 👩‍👩‍👧‍👦 et « guillemets », \\ et / et \"\n\nFin",
                viewMode = NoteViewMode.READ_ONLY,
                labels = listOf("日本語"),
            ),
            note("", ""),
            note("Longue", "Paragraphe d'une longue note. ".repeat(4_000)),
            note("Liste vide", type = Type.LIST, created = CREATED + 1),
        )
    }

    /** The labels of the dataset: those of the notes, and one that no note has. */
    private val labels = listOf("Travail", "Maison/Jardin", "Courses \"bio\"", "日本語", "À trier")

    /** Inserts the dataset as the app would hold it: its notes, a link between two, its labels. */
    private fun insertDataset() = runBlocking {
        val dao = database.getBaseNoteDao()
        val ids = dataset().map { dao.insert(it) }
        val body = "Voir la note mise en forme"
        dao.insert(
            note(
                "Lien vers une note",
                body,
                spans =
                    listOf(
                        SpanRepresentation(
                            5,
                            body.length,
                            link = true,
                            linkData = ids.first().createNoteUrl(Type.NOTE),
                        )
                    ),
            )
        )
        database.getLabelDao().insert(labels.mapIndexed { index, value -> Label(value, index) })
    }

    // --- Comparison ---

    /**
     * Every note of the app as the devices exchange it, its files by their content and the note of
     * a link by its title: what must be the same after any trip through a backup.
     */
    private fun contents(): List<String> = runBlocking {
        val notes = database.getBaseNoteDao().getAll()
        val titles = notes.associate { it.id to it.title }
        fun content(folder: File?, name: String) =
            File(folder!!, name).takeIf { it.isFile }?.readBytes()?.contentHashCode() ?: "missing"
        notes
            .map { stored ->
                val shared: Note = stored.toNote()
                shared
                    .copy(
                        spans =
                            shared.spans.map { span ->
                                val url = span.linkData
                                if (url != null && url.isNoteUrl()) {
                                    span.copy(
                                        linkData = "note:${titles[url.getNoteIdFromUrlOrNull()]}"
                                    )
                                } else span
                            },
                        images =
                            shared.images.map {
                                it.copy(
                                    localName =
                                        "${content(application.getCurrentImagesDirectory(), it.localName)}"
                                )
                            },
                        files =
                            shared.files.map {
                                it.copy(
                                    localName =
                                        "${content(application.getCurrentFilesDirectory(), it.localName)}"
                                )
                            },
                        audios =
                            shared.audios.map {
                                it.copy(
                                    name =
                                        "${content(application.getCurrentAudioDirectory(), it.name)}"
                                )
                            },
                    )
                    .toString()
            }
            .sorted()
    }

    private fun identities(): Map<String, String> = runBlocking {
        val sync = database.getSyncDao()
        database.getBaseNoteDao().getAll().associate {
            it.title to sync.getNoteSync(it.id)!!.syncId
        }
    }

    private fun labelValues() = runBlocking { database.getLabelDao().getArrayOfAll().toList() }

    private fun restore(zip: File, checkDuplicates: Boolean = true, password: String = "") =
        runBlocking {
            application.importZip(
                zip.toUri(),
                application.getBackupDir(),
                password,
                checkDuplicates,
            )
        }

    private fun reset() {
        database.clearAllTables()
        clearAttachments()
    }

    /** What the dataset is in an app that has just been given it. */
    private fun expected(): List<String> {
        insertDataset()
        return contents().also { reset() }
    }

    // --- Tests ---

    @Test
    fun `the backup of the dataset is the file the Linux app is tested with`() {
        if (recording) {
            insertDataset()
            androidBackup.parentFile!!.mkdirs()
            androidBackup.delete()
            val (notes, _) = runBlocking { application.exportAsZip(androidBackup.toUri()) }
            assertEquals(13, notes)
            reset()
        }
        val expected = expected()
        restore(androidBackup)
        assertEquals(expected, contents())
        assertEquals(labels.sorted(), labelValues().sorted())
    }

    @Test
    fun `a backup made by the Linux app from a backup of Android gives the same notes back`() {
        assumeTrue("made by the tests of the Linux app, once it exists", desktopBackup.isFile)
        restore(androidBackup)
        val identities = identities()
        reset()
        val expected = expected()

        restore(desktopBackup)
        assertEquals(expected, contents())
        // Each note is still the same note for the other devices
        assertEquals(identities, identities())
        assertEquals(labels.sorted(), labelValues().sorted())
        // The database of the Linux app is a database of this version of Android
        ZipFile(desktopBackup).use { zip ->
            val names = zip.fileHeaders.map { it.fileName }
            assertTrue(NotesDatabase.DATABASE_NAME in names)
            assertTrue(APPEARANCE_FILE_NAME in names)
            assertEquals(
                4,
                names.count {
                    it.startsWith("Images/") || it.startsWith("Files/") || it.startsWith("Audios/")
                },
            )
        }
    }

    @Test
    fun `restored next to the notes it was made from, the backup of the Linux app adds nothing`() {
        assumeTrue("made by the tests of the Linux app, once it exists", desktopBackup.isFile)
        restore(androidBackup)
        val before = contents()
        val identities = identities()
        restore(desktopBackup, checkDuplicates = true)
        assertEquals(before, contents())
        assertEquals(identities, identities())
    }

    @Test
    fun `restored without the check next to its notes, it adds them as other notes`() {
        assumeTrue("made by the tests of the Linux app, once it exists", desktopBackup.isFile)
        restore(androidBackup)
        val before = contents()
        val identities = identities().values.toSet()
        restore(desktopBackup, checkDuplicates = false)
        // Every note twice, the second ones under new identities: no note written over
        assertEquals((before + before).sorted(), contents())
        val all = runBlocking { database.getSyncDao().getAllNoteSync().map { it.syncId } }
        assertEquals(26, all.toSet().size)
        assertTrue(all.containsAll(identities))
    }

    private companion object {
        const val CREATED = 1_790_000_000_000L
    }
}
