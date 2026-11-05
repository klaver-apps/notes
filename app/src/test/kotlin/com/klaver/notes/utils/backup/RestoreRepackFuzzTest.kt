package com.klaver.notes.utils.backup

import android.app.Application
import android.os.Environment
import androidx.core.net.toUri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.commons.extensions.baseConfig
import com.klaver.commons.helpers.ACCENT_CORAL
import com.klaver.commons.helpers.ACCENT_OCEAN
import com.klaver.commons.helpers.THEME_MODE_DARK
import com.klaver.commons.helpers.THEME_MODE_LIGHT
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.Audio
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.getBackupDir
import com.klaver.notes.utils.getCurrentAudioDirectory
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.getExternalBackupsDirectory
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import net.lingala.zip4j.ZipFile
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
const val RR_FIRST = 50_000
const val RR_SEEDS = 8

/**
 * The restore after iteration 9 (database and attachments extracted by [extractEntryNoLinks],
 * `cache/backup` emptied even after a failure), on legitimate backups that went through other
 * tools: extracted then zipped again by `java.util.zip` (folder entries, any order, deflated), by
 * Windows (DOS attributes), 7-Zip (Unix extension), Info-ZIP (Unix rights), with backslashes as
 * separators, without the appearance. A legitimate backup must never be refused: same notes, same
 * attachments (contents) as the backup of origin.
 *
 * And a restore that fails (database of the backup damaged) leaves everything as it was: the notes,
 * the attachments, nothing left in the cache, and the appearance (BUG-10-03).
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class RestoreRepackFuzzTest {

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
        // As at the start of the app: created later, its migration would reset the theme
        NotesPreferences.getInstance(application)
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
        workDir = File(application.filesDir, "restore-repack").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        database.close()
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        application.deleteDatabase(NotesDatabase.DATABASE_NAME)
        application.getExternalBackupsDirectory().listFiles()?.forEach { it.deleteRecursively() }
        clearAttachments()
        workDir.deleteRecursively()
    }

    private fun attachmentFolders() =
        listOfNotNull(
            application.getCurrentImagesDirectory(),
            application.getCurrentFilesDirectory(),
            application.getCurrentAudioDirectory(),
        )

    private fun clearAttachments() =
        attachmentFolders().forEach { folder -> folder.listFiles()?.forEach { it.delete() } }

    private fun attachmentFiles(): Map<String, String> =
        attachmentFolders()
            .flatMap { folder -> folder.listFiles()?.toList() ?: listOf() }
            .associate { it.path to it.readText() }

    private fun randomNote(random: Random, index: Int): BaseNote {
        fun file(folder: File, extension: String): String =
            "${UUID.randomUUID()}.$extension"
                .also { File(folder, it).writeText("contents $index ${random.nextInt()}") }
        return BaseNote(
            id = 0,
            type = Type.NOTE,
            folder = Folder.entries.random(random),
            color = BaseNote.COLOR_DEFAULT,
            title = "Note $index ${listOf("", "é", "日本", "😀").random(random)}",
            pinned = false,
            timestamp = 1_000,
            modifiedTimestamp = 2_000,
            labels = listOf(),
            body = "Body $index",
            spans = listOf(),
            items = listOf(),
            images =
                List(random.nextInt(0, 3)) {
                    FileAttachment(
                        file(application.getCurrentImagesDirectory()!!, "jpg"),
                        "i.jpg",
                        "image/jpeg",
                    )
                },
            files =
                List(random.nextInt(0, 2)) {
                    FileAttachment(
                        file(application.getCurrentFilesDirectory()!!, "pdf"),
                        "f.pdf",
                        "application/pdf",
                    )
                },
            audios =
                List(random.nextInt(0, 2)) {
                    Audio(file(application.getCurrentAudioDirectory()!!, "m4a"), 1_000, 3_000)
                },
            reminders = listOf(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )
    }

    private fun BaseNote.comparable(): String {
        fun contents(folder: File?, name: String) =
            File(folder, name).takeIf { it.exists() }?.readText() ?: "missing"
        return "$title $folder $body images ${images.map { contents(application.getCurrentImagesDirectory(), it.localName) }} " +
            "files ${files.map { contents(application.getCurrentFilesDirectory(), it.localName) }} " +
            "audios ${audios.map { contents(application.getCurrentAudioDirectory(), it.name) }}"
    }

    private fun comparableNotes() =
        database.getBaseNoteDao().getAll().map { it.comparable() }.sorted()

    /** Every entry of [zip]: name and contents, in their order. */
    private fun entriesOf(zip: File): List<Pair<String, ByteArray>> {
        val zipFile = ZipFile(zip)
        return zipFile.fileHeaders.map { header ->
            header.fileName to zipFile.getInputStream(header).use { it.readBytes() }
        }
    }

    private class RawEntry(
        val name: String,
        val content: ByteArray,
        val attributes: Int,
        val unix: Boolean,
    )

    /** A ZIP written by hand, stored entries, names and external attributes exactly as given. */
    private fun rawZip(file: File, entries: List<RawEntry>) {
        val out = ByteArrayOutputStream()
        val central = ByteArrayOutputStream()
        fun ByteArrayOutputStream.le(value: Int, bytes: Int) {
            for (i in 0 until bytes) write((value ushr (8 * i)) and 0xFF)
        }
        for (entry in entries) {
            val name = entry.name.toByteArray(Charsets.UTF_8)
            val crc = CRC32().apply { update(entry.content) }.value.toInt()
            val offset = out.size()
            out.le(0x04034b50, 4)
            out.le(20, 2)
            out.le(0x0800, 2)
            out.le(0, 2)
            out.le(0, 2)
            out.le(0x21, 2)
            out.le(crc, 4)
            out.le(entry.content.size, 4)
            out.le(entry.content.size, 4)
            out.le(name.size, 2)
            out.le(0, 2)
            out.write(name)
            out.write(entry.content)
            central.le(0x02014b50, 4)
            central.le(if (entry.unix) (3 shl 8) or 20 else 20, 2)
            central.le(20, 2)
            central.le(0x0800, 2)
            central.le(0, 2)
            central.le(0, 2)
            central.le(0x21, 2)
            central.le(crc, 4)
            central.le(entry.content.size, 4)
            central.le(entry.content.size, 4)
            central.le(name.size, 2)
            central.le(0, 2)
            central.le(0, 2)
            central.le(0, 2)
            central.le(0, 2)
            central.le(entry.attributes, 4)
            central.le(offset, 4)
            central.write(name)
        }
        val centralOffset = out.size()
        out.write(central.toByteArray())
        out.le(0x06054b50, 4)
        out.le(0, 2)
        out.le(0, 2)
        out.le(entries.size, 2)
        out.le(entries.size, 2)
        out.le(central.size(), 4)
        out.le(centralOffset, 4)
        out.le(0, 2)
        file.writeBytes(out.toByteArray())
    }

    private val fileAttributes =
        listOf(
            (0x81A4 shl 16) to true, // Info-ZIP, macOS: -rw-r--r--
            (0x8180 shl 16) to true, // -rw-------
            (0x81B6 shl 16) to true, // -rw-rw-rw-
            ((0x81A4 shl 16) or 0x8020) to false, // 7-Zip on Windows
            0x20 to false, // Windows: archive
            0x21 to false, // Windows: archive, read only
            0 to false, // java.util.zip
        )

    /** [entries] packed again as another tool would, by [way]. */
    private fun repack(
        way: Int,
        entries: List<Pair<String, ByteArray>>,
        random: Random,
        into: File,
    ): String {
        when (way) {
            0 -> {
                // java.util.zip: deflated, any order, folder entries, no attributes
                ZipOutputStream(into.outputStream()).use { out ->
                    val folders =
                        entries
                            .mapNotNull { (name, _) ->
                                name.substringBeforeLast('/', "").takeIf { it.isNotEmpty() }
                            }
                            .distinct()
                    (folders.map { "$it/" to ByteArray(0) } + entries).shuffled(random).forEach {
                        (name, bytes) ->
                        out.putNextEntry(ZipEntry(name))
                        out.write(bytes)
                        out.closeEntry()
                    }
                }
                return "java.util.zip"
            }
            1 -> {
                val (attributes, unix) = fileAttributes.random(random)
                rawZip(
                    into,
                    entries.shuffled(random).map { (name, bytes) ->
                        RawEntry(name, bytes, attributes, unix)
                    },
                )
                return "attributes ${Integer.toHexString(attributes)}"
            }
            2 -> {
                // Windows tools: backslashes as separators
                rawZip(
                    into,
                    entries.map { (name, bytes) ->
                        RawEntry(name.replace('/', '\\'), bytes, 0x20, false)
                    },
                )
                return "backslashes"
            }
            else -> {
                rawZip(
                    into,
                    entries
                        .filter { it.first != APPEARANCE_FILE_NAME }
                        .map { (name, bytes) ->
                            val (attributes, unix) = fileAttributes.random(random)
                            RawEntry(name, bytes, attributes, unix)
                        },
                )
                return "no appearance, attributes per entry"
            }
        }
    }

    private fun restore(zip: File) = runBlocking {
        application.importZip(zip.toUri(), application.getBackupDir(), "", false)
    }

    @Test
    fun `a legitimate backup packed again by another tool is restored the same`() {
        val failures = mutableListOf<String>()
        for (seed in RR_FIRST until RR_FIRST + RR_SEEDS) {
            val random = Random(seed)
            val notes = List(random.nextInt(1, 5)) { randomNote(random, it) }
            runBlocking { notes.forEach { database.getBaseNoteDao().insert(it) } }
            val expected = comparableNotes()
            val original = File(workDir, "backup$seed.zip")
            runBlocking { application.exportAsZip(original.toUri(), password = "") }
            val entries = entriesOf(original)
            for (way in 0..3) {
                database.clearAllTables()
                clearAttachments()
                val zip = File(workDir, "repacked$seed-$way.zip")
                val how = repack(way, entries, random, zip)

                val error = runCatching { restore(zip) }.exceptionOrNull()

                val restored = comparableNotes()
                if (error != null || restored != expected) {
                    failures +=
                        "seed $seed, $how: $error\n  expected $expected\n  restored $restored"
                }
                val left = application.getBackupDir().list()!!.toList()
                if (left.isNotEmpty()) failures += "seed $seed, $how: left in cache/backup $left"
            }
            database.clearAllTables()
            clearAttachments()
            if (failures.size > 5) break
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }

    /** A backup of the notes of now, its database replaced by [database] (damaged). */
    private fun damagedBackup(name: String, database: ByteArray): File {
        val original = File(workDir, "$name-original.zip")
        runBlocking { application.exportAsZip(original.toUri(), password = "") }
        val zip = File(workDir, "$name.zip")
        rawZip(
            zip,
            entriesOf(original).map { (entry, bytes) ->
                RawEntry(
                    entry,
                    if (entry == NotesDatabase.DATABASE_NAME) database else bytes,
                    0x81A4 shl 16,
                    true,
                )
            },
        )
        return zip
    }

    @Test
    fun `a restore that fails leaves the notes, the attachments and the cache as they were`() {
        val failures = mutableListOf<String>()
        for (seed in RR_FIRST until RR_FIRST + RR_SEEDS) {
            val random = Random(seed + 1_000_000)
            database.clearAllTables()
            clearAttachments()
            val notes = List(random.nextInt(1, 4)) { randomNote(random, it) }
            runBlocking { notes.forEach { database.getBaseNoteDao().insert(it) } }
            val damage =
                when (random.nextInt(3)) {
                    0 -> random.nextBytes(random.nextInt(0, 5000))
                    1 -> "SQLite format 3\u0000".toByteArray() + random.nextBytes(200)
                    else -> ByteArray(0)
                }
            val zip = damagedBackup("damaged$seed", damage)
            val notesBefore = comparableNotes()
            val filesBefore = attachmentFiles()

            val error = runCatching { restore(zip) }.exceptionOrNull()

            if (error == null && comparableNotes() != notesBefore) {
                failures += "seed $seed: a damaged backup changed the notes without failing"
            }
            if (comparableNotes() != notesBefore)
                failures += "seed $seed: notes changed by a restore that failed: $error"
            if (attachmentFiles() != filesBefore)
                failures += "seed $seed: attachments changed: $error"
            val left = application.getBackupDir().list()!!.toList()
            if (left.isNotEmpty()) failures += "seed $seed: left in cache/backup $left"
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }

    /**
     * BUG-10-03: the appearance of the backup is applied as soon as the database is extracted,
     * before it is read: a restore that then fails (database of the backup damaged, encrypted
     * without its key, storage full while the notes are written) is told as failed ("Invalid
     * backup"), but the theme and the accent of the app are changed.
     */
    @Ignore("BUG-10-03: a restore that fails changes the theme and the accent anyway")
    @Test
    fun `a restore that fails leaves the appearance as it was`() {
        runBlocking { database.getBaseNoteDao().insert(randomNote(Random(1), 0)) }
        application.baseConfig.themeMode = THEME_MODE_DARK
        application.baseConfig.accentChoice = ACCENT_OCEAN
        val zip = damagedBackup("damaged", "not a database".toByteArray())
        assertEquals(
            JSONObject(
                    ZipFile(zip)
                        .let { it.getInputStream(it.getFileHeader(APPEARANCE_FILE_NAME)) }
                        .use { it.readBytes().decodeToString() }
                )
                .getInt(NotesPreferences.THEME_MODE_KEY),
            THEME_MODE_DARK,
        )
        application.baseConfig.themeMode = THEME_MODE_LIGHT
        application.baseConfig.accentChoice = ACCENT_CORAL

        val error = runCatching { restore(zip) }.exceptionOrNull()

        assertEquals("the restore fails", true, error != null)
        assertEquals(
            "appearance after a restore that failed",
            THEME_MODE_LIGHT to ACCENT_CORAL,
            application.baseConfig.themeMode to application.baseConfig.accentChoice,
        )
    }
}
