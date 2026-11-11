package com.klaver.notes.utils

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.print.PdfPrintListener
import android.print.printPdf
import androidx.documentfile.provider.DocumentFile
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.edit.NoteModel.FileType
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.backup.exportPdfFile
import com.klaver.notes.utils.backup.importFile
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.attribute.BasicFileAttributeView
import java.nio.file.attribute.FileTime
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/**
 * Fuzz of the temporary files of iteration 8 ([TemporaryFiles], [deleteOrphanTemporaryFiles]):
 * - the cleanup at start deletes exactly the files left by operations cut short, never an
 *   attachment, a file in use, a file of another kind, a file outside of its folders, nor the
 *   target of a link (links to folders in the cache: BUG-9-02, left out here);
 * - imports of attachments that run, fail (stream cut, as a storage full), find their folder read
 *   only, or can't be renamed, while the cleanup runs: each one gives its whole file or no file;
 * - exports to PDF of several notes, printed in any order, some failing, while the cleanup runs:
 *   each file chosen gets the PDF of its own note, no temporary file is left.
 *
 * Fixed seeds; on failure, the seed and the steps are in the message.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class TemporaryFilesFuzzTest {

    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val day = 24 * 60 * 60 * 1000L
    private lateinit var outside: File

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        NotesPreferences.clearInstance()
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        outside = Files.createTempDirectory("temporary_files_outside_").toFile()
        clear()
    }

    @After
    fun tearDown() {
        unmockkAll()
        clear()
        unlinkAll(outside)
        outside.setWritable(true)
        outside.deleteRecursively()
        NotesPreferences.clearInstance()
    }

    private fun unlinkAll(root: File) {
        root.walkBottomUp().forEach { file ->
            if (Files.isSymbolicLink(file.toPath())) file.delete()
        }
    }

    private fun attachmentFolders() =
        listOf(
            application.getPrivateImagesDirectory(),
            application.getPrivateFilesDirectory(),
            application.getExternalMediaDirectory(SUBFOLDER_IMAGES),
            application.getExternalMediaDirectory(SUBFOLDER_FILES),
        )

    private fun otherFolders() =
        listOf(
            application.getPrivateAudioDirectory(),
            application.getExternalMediaDirectory(SUBFOLDER_AUDIOS),
            application.getExternalMediaDirectory(SUBFOLDER_BACKUPS),
            application.filesDir,
        )

    private fun clear() {
        (attachmentFolders() + otherFolders() + application.getExportedPath()).forEach { folder ->
            folder.setWritable(true)
            unlinkAll(folder)
            folder.listFiles()?.forEach { if (it.name != "attachments") it.deleteRecursively() }
        }
        unlinkAll(application.cacheDir)
        application.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
    }

    private fun uuid(random: Random) = UUID(random.nextLong(), random.nextLong()).toString()

    /** A file of the fuzz: whether the cleanup must delete it. */
    private class Entry(val file: File, val deleted: Boolean, val what: String) {
        val bytes: ByteArray? = if (file.isFile && !isLink()) file.readBytes() else null

        fun isLink() = Files.isSymbolicLink(file.toPath())

        fun exists() = isLink() || file.exists()
    }

    private fun File.write(name: String, modified: Long, random: Random): File =
        File(this, name).apply {
            parentFile!!.mkdirs()
            writeBytes(random.nextBytes(random.nextInt(1, 200)))
            setLastModified(modified)
        }

    private fun File.link(name: String, target: File): File =
        File(this, name).apply { Files.createSymbolicLink(toPath(), target.toPath()) }

    @Test
    fun `the cleanup at start deletes exactly the files left, and nothing else`() {
        // Kinds of file seen, deleted or kept: the fuzz must see each one
        val seen = mutableMapOf<String, Int>()
        repeat(60) { seed ->
            clear()
            val random = Random(9_000 + seed)
            val now = System.currentTimeMillis()
            // The start of the process: some minutes ago
            val startedBefore = now - random.nextLong(60_000, 30 * 60_000)
            // Before the start of the process: less than a day ago, or more (cache)
            val before =
                startedBefore -
                    if (random.nextBoolean()) random.nextLong(60_000, 20 * 60 * 60_000)
                    else random.nextLong(day + 2 * 60 * 60_000, 3 * day)
            val since = now - random.nextLong(0, 30_000)
            val entries = mutableListOf<Entry>()
            val inUse = mutableListOf<File>()
            // Targets of links, outside of every folder cleaned
            val target = outside.write("target-${uuid(random)}.jpg", before, random)
            entries += Entry(target, false, "target of a link")
            val targetFolder =
                File(outside, "folder-${uuid(random)}").apply {
                    mkdirs()
                    write("inside.jpg", before, random)
                    setLastModified(before)
                }
            entries += Entry(File(targetFolder, "inside.jpg"), false, "file of a linked folder")

            val folders =
                attachmentFolders().map { it to true } + otherFolders().map { it to false }
            for ((folder, cleaned) in folders + (application.getExportedPath() to true)) {
                val isExported = folder == application.getExportedPath()
                val legacy = if (isExported) "temp.pdf" else "Temp"
                repeat(random.nextInt(0, 9)) {
                    val old = random.nextBoolean()
                    val time = if (old) before else since
                    val suffix = if (isExported || random.nextBoolean()) ".pdf" else ".tmp"
                    when (random.nextInt(9)) {
                        0 -> {
                            val name =
                                "${uuid(random)}.${listOf("jpg", "png", "pdf", "m4a").random(random)}"
                            entries += Entry(folder.write(name, time, random), false, "attachment")
                        }
                        1,
                        2 -> {
                            val name = "${TemporaryFiles.PREFIX}${uuid(random)}$suffix"
                            entries +=
                                Entry(folder.write(name, time, random), cleaned && old, "temporary")
                        }
                        3 -> {
                            // In use: registered, then written, even with an old date
                            val file = TemporaryFiles.create(folder, suffix)
                            file.writeBytes(random.nextBytes(50))
                            file.setLastModified(time)
                            inUse += file
                            entries += Entry(file, false, "in use")
                        }
                        4 -> {
                            val name =
                                if (random.nextBoolean()) legacy
                                else listOf("Temp", "temp.pdf", "Temp.m4a").random(random)
                            if (!File(folder, name).exists()) {
                                entries +=
                                    Entry(
                                        folder.write(name, time, random),
                                        cleaned && old && name == legacy,
                                        "legacy name",
                                    )
                            }
                        }
                        5 -> {
                            val name =
                                listOf(
                                        "tmp-${uuid(random)}.tmp",
                                        "${uuid(random)}.tmp",
                                        "Temp.pdf",
                                        ".tmp",
                                        ".nomedia",
                                        "temp",
                                        "_${TemporaryFiles.PREFIX}${uuid(random)}.tmp",
                                        " ${TemporaryFiles.PREFIX}${uuid(random)}.tmp",
                                    )
                                    .random(random)
                            if (!File(folder, name).exists()) {
                                entries +=
                                    Entry(folder.write(name, time, random), false, "lookalike")
                            }
                        }
                        6 -> {
                            // A folder whose name is the one of a temporary file
                            val dir = File(folder, "${TemporaryFiles.PREFIX}${uuid(random)}.tmp")
                            val inside = dir.write("inside", time, random)
                            dir.setLastModified(time)
                            entries += Entry(dir, false, "folder named as a temporary file")
                            entries += Entry(inside, false, "file of such a folder")
                        }
                        7 -> {
                            // A link named as a temporary file, to a file elsewhere: the link only
                            val link =
                                folder.link("${TemporaryFiles.PREFIX}${uuid(random)}.tmp", target)
                            // The date of a link is the one of its target
                            entries += Entry(link, cleaned, "link to a file")
                        }
                        8 -> {
                            val link =
                                folder.link(
                                    "${TemporaryFiles.PREFIX}${uuid(random)}.tmp",
                                    targetFolder,
                                )
                            entries += Entry(link, false, "link to a folder")
                        }
                    }
                }
            }

            // The cache: working files of backups, exports and imports of notes
            val cache = application.cacheDir
            val oldCache = now - random.nextLong(day + 60 * 60_000, 30 * day)
            val recentCache = now - random.nextLong(0, day - 60 * 60_000)
            repeat(random.nextInt(0, 12)) {
                val old = random.nextBoolean()
                val time = if (old) oldCache else recentCache
                val digits = random.nextLong(0, Long.MAX_VALUE).toString()
                when (random.nextInt(8)) {
                    0 ->
                        entries +=
                            Entry(cache.write("export${digits}tmp", time, random), old, "export")
                    1 -> entries += Entry(cache.write("copy$digits.zip", time, random), old, "copy")
                    2,
                    3 -> {
                        val name =
                            if (random.nextBoolean()) "auto_backup_${uuid(random)}"
                            else "imports_${uuid(random)}"
                        val dir = File(cache, name)
                        val inside = File(dir, "previous").write("NotallyDatabase", time, random)
                        File(dir, "previous").setLastModified(time)
                        dir.setLastModified(time)
                        entries += Entry(dir, old, "working folder")
                        entries += Entry(inside, old, "file of a working folder")
                    }
                    4 -> {
                        val backup = File(cache, "backup").apply { mkdirs() }
                        val name =
                            listOf("TEMP.zip", "NotallyDatabase", "NotallyDatabase-decrypted")
                                .random(random)
                        if (!File(backup, name).exists()) {
                            entries += Entry(backup.write(name, time, random), old, "restoration")
                        }
                    }
                    5 -> {
                        if (!File(cache, "appearance.json").exists()) {
                            entries +=
                                Entry(
                                    cache.write("appearance.json", time, random),
                                    old,
                                    "appearance",
                                )
                        }
                    }
                    6 -> {
                        // Never: the drafts of the plain text editor, the copies of the database
                        // (removeLeftoverCopies), the files of SQLCipherUtils, other names
                        val name =
                            listOf(
                                    "plain_text_drafts/${uuid(random)}",
                                    "plain_text_drafts/${uuid(random)}.tmp",
                                    "NotallyDatabase${digits}_ENCRYPT",
                                    "NotallyDatabase_IMPORT",
                                    "sqlcipherutils${digits}tmp",
                                    "exporter.txt",
                                    "copy.zip",
                                    "export.tmp",
                                    "exporttmp",
                                    "auto_backup_notes.txt",
                                    "imports_x",
                                    "appearance.json.bak",
                                    "previous$digits.zip",
                                )
                                .random(random)
                        if (!File(cache, name).exists()) {
                            entries +=
                                Entry(
                                    cache.write(name, time, random),
                                    false,
                                    "other file of the cache",
                                )
                        }
                    }
                    7 -> {
                        // A link in the cache root, named as a working file, to a file or to a
                        // folder: never its target nor what the folder holds (BUG-9-02)
                        val link =
                            cache.link(
                                "export${digits}tmp",
                                if (random.nextBoolean()) target else targetFolder,
                            )
                        // Dated by itself, never by its target (BUG-9-02): old or recent,
                        // whatever the date of the target
                        val linkTime = if (random.nextBoolean()) before else since
                        Files.getFileAttributeView(
                                link.toPath(),
                                BasicFileAttributeView::class.java,
                                LinkOption.NOFOLLOW_LINKS,
                            )
                            .setTimes(FileTime.fromMillis(linkTime), null, null)
                        entries += Entry(link, linkTime < now - day, "link in the cache")
                    }
                }
            }
            File(cache, "backup").takeIf { it.isDirectory }?.setLastModified(recentCache)

            val steps =
                entries.joinToString("\n") { "  ${it.what}: ${it.file} deleted=${it.deleted}" }
            entries.forEach { seen.merge("${it.what} deleted=${it.deleted}", 1, Int::plus) }
            val count = application.deleteOrphanTemporaryFiles(startedBefore)

            for (entry in entries) {
                val message = "seed ${9_000 + seed}, ${entry.what} '${entry.file.name}'\n$steps"
                assertEquals(message, !entry.deleted, entry.exists())
                if (!entry.deleted && entry.bytes != null) {
                    assertArrayEquals(message, entry.bytes, entry.file.readBytes())
                }
            }
            assertEquals(
                "seed ${9_000 + seed}: count",
                entries.count { it.deleted && it.what != "file of a working folder" },
                count,
            )
            assertTrue("seed ${9_000 + seed}: target of the links", target.isFile)
            // Idempotent: nothing more the second time
            assertEquals(
                "seed ${9_000 + seed}: second run",
                0,
                application.deleteOrphanTemporaryFiles(startedBefore),
            )
            inUse.forEach { TemporaryFiles.release(it) }
            inUse.forEach { assertTrue("seed ${9_000 + seed}: released", !it.exists()) }
        }
        listOf(
                "attachment deleted=false",
                "temporary deleted=true",
                "temporary deleted=false",
                "in use deleted=false",
                "legacy name deleted=true",
                "legacy name deleted=false",
                "lookalike deleted=false",
                "folder named as a temporary file deleted=false",
                "link to a file deleted=true",
                "link to a folder deleted=false",
                "working folder deleted=true",
                "working folder deleted=false",
                "restoration deleted=true",
                "restoration deleted=false",
                "other file of the cache deleted=false",
                "link in the cache deleted=true",
                "link in the cache deleted=false",
            )
            .forEach { kind -> assertTrue("never seen: $kind ($seen)", (seen[kind] ?: 0) > 0) }
    }

    /** A stream of [bytes]: [onRead] is called before each read, with the count read so far. */
    private class Stream(private val bytes: ByteArray, private val onRead: (Int) -> Unit) :
        InputStream() {
        private var read = 0

        override fun read(): Int {
            onRead(read)
            if (read >= bytes.size) return -1
            return bytes[read++].toInt() and 0xff
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            onRead(read)
            if (read >= bytes.size) return -1
            val count = minOf(len, bytes.size - read, 997)
            System.arraycopy(bytes, read, b, off, count)
            read += count
            return count
        }
    }

    private enum class Outcome {
        WHOLE,
        CUT,
        READ_ONLY_RENAME,
    }

    /**
     * Imports of attachments in the four folders: most go whole, some have their stream cut (a
     * storage full, a file of the cloud lost), some find their folder read only when renaming. The
     * cleanup runs while they are all halfway (start of the process: now, so every file is older).
     * Afterwards, an import whole gave its file, exactly; another gave no attachment file.
     */
    @Test
    fun `imports that end well or badly while the cleanup runs give whole files or none`() {
        val resolver = shadowOf(application.contentResolver)
        var whole = 0
        var failed = 0
        var keptByReadOnly = 0
        repeat(12) { round ->
            clear()
            val random = Random(9_100 + round)
            val folders = attachmentFolders()
            val count = random.nextInt(2, 7)
            val halfway = CountDownLatch(count)
            val resume = CountDownLatch(1)
            val readOnlyFolder = folders.random(random)
            val plans =
                List(count) { index ->
                    val folder =
                        if (random.nextInt(3) == 0) readOnlyFolder else folders.random(random)
                    val outcome =
                        when {
                            folder == readOnlyFolder && random.nextBoolean() ->
                                Outcome.READ_ONLY_RENAME
                            random.nextInt(4) == 0 -> Outcome.CUT
                            else -> Outcome.WHOLE
                        }
                    Triple(folder, outcome, random.nextBytes(random.nextInt(2_000, 40_000)))
                }
            val description =
                plans
                    .mapIndexed { index, (folder, outcome, bytes) ->
                        "import $index: ${folder.path.substringAfterLast("dataDir")}, $outcome, ${bytes.size} bytes"
                    }
                    .joinToString("\n")
            val anyReadOnly = plans.any { it.second == Outcome.READ_ONLY_RENAME }
            plans.forEachIndexed { index, (_, outcome, bytes) ->
                val uri = Uri.parse("content://fuzz/$round/$index.pdf")
                var paused = false
                resolver.registerInputStream(
                    uri,
                    Stream(bytes) { read ->
                        if (!paused && read >= bytes.size / 2) {
                            paused = true
                            halfway.countDown()
                            resume.await(20, TimeUnit.SECONDS)
                        }
                        if (outcome == Outcome.CUT && read >= bytes.size * 3 / 4) {
                            throw IOException("No space left on device")
                        }
                        if (outcome == Outcome.READ_ONLY_RENAME && read >= bytes.size) {
                            // The end of the copy: the folder becomes read only before the rename
                            readOnlyFolder.setWritable(false)
                        }
                    },
                )
            }
            val results = arrayOfNulls<Pair<FileAttachment?, Any?>>(count)
            val threads = plans.mapIndexed { index, (folder, _, _) ->
                thread {
                    results[index] = runBlocking {
                        application.importFile(
                            Uri.parse("content://fuzz/$round/$index.pdf"),
                            folder,
                            FileType.ANY,
                            proposedMimeType = "application/pdf",
                        )
                    }
                }
            }
            assertTrue("round $round: halfway\n$description", halfway.await(20, TimeUnit.SECONDS))
            // The cleanup of a start of the app now: every file is older than it
            application.deleteOrphanTemporaryFiles(Long.MAX_VALUE)
            resume.countDown()
            threads.forEach { it.join(30_000) }
            folders.forEach { it.setWritable(true) }

            val attachments = mutableSetOf<File>()
            plans.forEachIndexed { index, (folder, outcome, bytes) ->
                val (attachment, error) =
                    checkNotNull(results[index]) {
                        "round $round: import $index not ended\n$description"
                    }
                val message = "round $round, import $index: $error\n$description"
                // Another import of the folder read only can make it read only before this rename
                val failedByOther = folder == readOnlyFolder && anyReadOnly
                when {
                    outcome == Outcome.WHOLE && !failedByOther -> {
                        val file = File(folder, attachment!!.localName)
                        assertArrayEquals(message, bytes, file.readBytes())
                        attachments += file
                        whole++
                    }
                    attachment != null -> {
                        // Renamed before the folder became read only: whole
                        val file = File(folder, attachment.localName)
                        assertArrayEquals(message, bytes, file.readBytes())
                        attachments += file
                    }
                    else -> {
                        assertTrue(message, error != null)
                        failed++
                    }
                }
            }
            // Nothing else than the attachments, except temporary files that the folder read
            // only kept (deleted at the next start)
            val left = folders.flatMap { folder -> folder.listFiles()!!.toList() }
            val extra = left.filter { it !in attachments }
            extra.forEach { file ->
                assertTrue(
                    "round $round: '${file.name}' left\n$description",
                    TemporaryFiles.isTemporary(file.name) && file.parentFile == readOnlyFolder,
                )
            }
            assertEquals(
                "round $round: kept until the next start\n$description",
                extra.size,
                application.deleteOrphanTemporaryFiles(Long.MAX_VALUE),
            )
            attachments.forEach { assertTrue("round $round: ${it.name}", it.isFile) }
            keptByReadOnly += extra.size
        }
        assertTrue("whole $whole, failed $failed, kept $keptByReadOnly", whole > 0 && failed > 0)
        // Unless run as root, which can write in a folder read only
        if (System.getProperty("user.name") != "root") {
            assertTrue("no temporary file kept by a folder read only", keptByReadOnly > 0)
        }
    }

    private fun note(index: Int) =
        BaseNote(
            id = 0,
            type = Type.NOTE,
            folder = Folder.NOTES,
            color = BaseNote.COLOR_DEFAULT,
            title = "Note $index",
            pinned = false,
            timestamp = 0,
            modifiedTimestamp = 0,
            labels = listOf(),
            body = "Body of note $index",
            spans = listOf(),
            items = listOf(),
            images = listOf(),
            files = listOf(),
            audios = listOf(),
            reminders = listOf(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    /**
     * Notes exported to PDF at once, by one or two exports: every print writes its file in pieces,
     * in any order, then ends (well, or failing), in any order; the cleanup of a start runs at any
     * moment. Each file chosen gets the PDF of its note, or nothing if its print failed, and no
     * temporary file is left.
     */
    @Test
    fun `notes exported to PDF in any order, some failing, each get their own PDF`() {
        val prints = mutableListOf<Pair<DocumentFile, PdfPrintListener>>()
        mockkStatic("android.print.PdfExtensionsKt")
        every { any<Context>().printPdf(any(), any(), any()) } answers
            {
                prints += secondArg<DocumentFile>() to arg<PdfPrintListener>(3)
            }
        val outputs = File(application.filesDir, "pdf-fuzz")
        repeat(150) { round ->
            prints.clear()
            outputs.deleteRecursively()
            outputs.mkdirs()
            val random = Random(9_200 + round)
            val count = random.nextInt(1, 7)
            val pdfs =
                List(count) {
                    "%PDF-1.4\n".toByteArray() +
                        random.nextBytes(random.nextInt(0, 5_000)) +
                        "\n%%EOF\n".toByteArray()
                }
            val failing = List(count) { random.nextInt(5) == 0 }
            val successes = mutableListOf<Int>()
            val failures = mutableListOf<Int>()
            val outputFiles =
                List(count) { index ->
                    File(outputs, "note$index.pdf").also { output ->
                        output.createNewFile()
                        exportPdfFile(
                            application,
                            note(index),
                            DocumentFile.fromFile(output),
                            pdfPrintListener =
                                object : PdfPrintListener {
                                    override fun onSuccess(file: DocumentFile) {
                                        successes += index
                                    }

                                    override fun onFailure(message: CharSequence?) {
                                        failures += index
                                    }
                                },
                        )
                    }
                }
            assertEquals(count, prints.size)
            // Steps: write a piece of a PDF, end a print, or run the cleanup
            val written = IntArray(count)
            val ended = BooleanArray(count)
            val steps = mutableListOf<String>()
            while (ended.any { !it }) {
                val index = (0 until count).filter { !ended[it] }.random(random)
                val (file, listener) = prints[index]
                when {
                    random.nextInt(8) == 0 -> {
                        steps += "cleanup"
                        application.deleteOrphanTemporaryFiles(Long.MAX_VALUE)
                    }
                    written[index] < pdfs[index].size &&
                        (failing[index] || random.nextInt(3) != 0) -> {
                        val end = minOf(pdfs[index].size, written[index] + random.nextInt(1, 2_000))
                        steps += "write $index ${written[index]}..$end"
                        RandomAccessFile(File(file.uri.path!!), "rw").use {
                            it.seek(written[index].toLong())
                            it.write(pdfs[index], written[index], end - written[index])
                        }
                        written[index] = end
                        if (failing[index] && random.nextBoolean()) {
                            steps += "fail $index"
                            ended[index] = true
                            listener.onFailure("write failed")
                        }
                    }
                    written[index] >= pdfs[index].size -> {
                        ended[index] = true
                        if (failing[index]) {
                            steps += "fail $index"
                            listener.onFailure("write failed")
                        } else {
                            steps += "end $index"
                            listener.onSuccess(file)
                        }
                    }
                }
            }
            val message =
                "round $round, ${count} notes, failing $failing\n${steps.joinToString("\n")}"
            assertEquals(message, (0 until count).filter { !failing[it] }, successes.sorted())
            assertEquals(message, (0 until count).filter { failing[it] }, failures.sorted())
            outputFiles.forEachIndexed { index, output ->
                if (failing[index]) {
                    assertEquals(message, 0L, output.length())
                } else {
                    assertArrayEquals("$message\nnote $index", pdfs[index], output.readBytes())
                }
            }
            assertEquals(
                message,
                emptyList<String>(),
                application.getExportedPath().list()!!.toList(),
            )
        }
        outputs.deleteRecursively()
    }
}
