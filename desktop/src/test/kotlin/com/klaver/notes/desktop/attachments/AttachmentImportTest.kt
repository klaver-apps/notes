package com.klaver.notes.desktop.attachments

import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.desktop.data.TestDataDir
import com.klaver.notes.desktop.data.containsPlainText
import com.klaver.notes.desktop.editor.pngFile
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import java.nio.file.attribute.PosixFilePermissions
import javax.imageio.ImageIO
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The files of the computer added to a note, as `importFile` of Android: images of the formats
 * Android shows (others refused with its reasons), any file, the names (random, with the extension,
 * the original kept), the types, encrypted in the attachments; the files in clear only in the
 * private folder.
 */
class AttachmentImportTest {
    private val data = TestDataDir()
    private val storage: NotesStorage = data.open()
    private val dir: File = Files.createTempDirectory("notes-import-test").toFile()
    private val importer = AttachmentImporter(storage.attachments)

    @After
    fun tearDown() {
        storage.close()
        data.delete()
        check(dir.deleteRecursively())
    }

    @Test
    fun imageFormatsAreKnownByTheirContent() {
        val png = pngFile(dir, "a.png").readBytes()
        assertEquals(ImageType.PNG, ImageType.of(png))
        val jpeg = File(dir, "b.jpg")
        ImageIO.write(ImageIO.read(File(dir, "a.png")), "jpg", jpeg)
        assertEquals(ImageType.JPEG, ImageType.of(jpeg.readBytes()))
        val webp = "RIFF\u0000\u0000\u0000\u0000WEBPVP8 ".toByteArray(Charsets.ISO_8859_1)
        assertEquals(ImageType.WEBP, ImageType.of(webp))
        assertNull(ImageType.of("GIF89a......".toByteArray()))
        assertTrue(ImageType.isOtherImage("GIF89a......".toByteArray()))
        assertTrue(ImageType.isOtherImage("BM..........".toByteArray()))
        assertFalse(ImageType.isOtherImage("hello world!".toByteArray()))
    }

    @Test
    fun imagesAreAddedEncryptedUnderANewName() {
        val source = pngFile(dir, "plage d'été.png")
        // The extension is the one of the format, not of the name
        val misnamed = File(dir, "photo.jpeg").also { source.copyTo(it) }
        val result = importer.addImages(listOf(source, misnamed))
        assertEquals(emptyList<ImportError>(), result.errors)
        assertEquals(2, result.added.size)
        val first = result.added[0]
        assertEquals("plage d'été.png", first.originalName)
        assertEquals("image/png", first.mimeType)
        assertTrue(first.localName, first.localName.matches(Regex("[0-9a-f-]{36}\\.png")))
        assertEquals("photo.jpeg", result.added[1].originalName)
        assertTrue(result.added[1].localName.endsWith(".png"))
        assertArrayEquals(
            source.readBytes(),
            storage.attachments.readBytes(AttachmentKind.IMAGE, first.localName),
        )
        // Encrypted: the PNG signature is nowhere in the data folder
        assertFalse(containsPlainText(storage.dataDir, "IHDR"))
    }

    @Test
    fun imagesAndroidRefusesAreRefused() {
        val gif =
            File(dir, "anim.gif").apply {
                writeBytes("GIF89a\u0001\u0000\u0001\u0000".toByteArray())
            }
        val text = File(dir, "notes.png").apply { writeText("not an image") }
        val missing = File(dir, "gone.png")
        val result = importer.addImages(listOf(gif, text, missing))
        assertEquals(emptyList<Any>(), result.added)
        assertEquals(
            listOf(
                ImportError("anim.gif", ImportErrorReason.FORMAT_NOT_SUPPORTED),
                ImportError("notes.png", ImportErrorReason.INVALID_IMAGE),
                ImportError("gone.png", ImportErrorReason.UNKNOWN),
            ),
            result.errors,
        )
    }

    @Test
    fun filesKeepTheirExtensionAndType() {
        val pdf = File(dir, "Réservation.pdf").apply { writeBytes("%PDF-1.4 test".toByteArray()) }
        val noExtension = File(dir, "LISEZMOI").apply { writeText("texte") }
        var progress = 0
        val result = importer.addFiles(listOf(pdf, noExtension)) { progress = it }
        assertEquals(2, progress)
        val (first, second) = result.added
        assertEquals("Réservation.pdf", first.originalName)
        assertEquals("application/pdf", first.mimeType)
        assertTrue(first.localName.endsWith(".pdf"))
        assertFalse(second.localName.contains('.'))
        assertTrue(second.mimeType.isNotEmpty())
        assertArrayEquals(
            pdf.readBytes(),
            storage.attachments.readBytes(AttachmentKind.FILE, first.localName),
        )
    }

    @Test
    fun droppedFilesGoToImagesOrFiles() {
        val png = pngFile(dir, "carte.png")
        val pdf = File(dir, "plan.pdf").apply { writeBytes("%PDF-1.4".toByteArray()) }
        val gif = File(dir, "anim.gif").apply { writeBytes("GIF89a".toByteArray()) }
        val (images, files) = importer.addDropped(listOf(png, pdf, gif, dir))
        assertEquals(listOf("carte.png"), images.added.map { it.originalName })
        // A GIF is not an image of a note (Android refuses it): it is kept as a file
        assertEquals(listOf("plan.pdf", "anim.gif"), files.added.map { it.originalName })
    }

    @Test
    fun privateFolderIsTheUsersOnlyAndClearedAfterwards() {
        val runtime = Files.createTempDirectory("notes-runtime").toFile()
        try {
            val environment = mapOf("XDG_RUNTIME_DIR" to runtime.path)
            val temp = PrivateTemp.forThisProcess(storage.dataDir, environment)
            assertTrue(temp.directory.path.startsWith(runtime.path))
            val folder = temp.newDirectory()
            assertEquals(
                setOf(
                    PosixFilePermission.OWNER_READ,
                    PosixFilePermission.OWNER_WRITE,
                    PosixFilePermission.OWNER_EXECUTE,
                ),
                Files.getPosixFilePermissions(temp.directory.toPath()),
            )
            File(folder, "x").writeText("x")
            // Left by an app that was killed (a process that doesn't exist)
            val left = File(temp.directory.parentFile, "999999999").apply { mkdirs() }
            PrivateTemp.sweep(storage.dataDir, environment)
            assertFalse(left.exists())
            assertTrue(temp.directory.exists())
            temp.clear()
            assertFalse(temp.directory.exists())
            // Without a runtime folder nor shared memory: in the data folder
            val fallback =
                PrivateTemp.forThisProcess(storage.dataDir, emptyMap(), File(runtime, "no-shm"))
            assertTrue(fallback.directory.path.startsWith(storage.dataDir.path))
        } finally {
            runtime.deleteRecursively()
        }
    }

    /**
     * Without `$XDG_RUNTIME_DIR`, the copies in clear stay in memory (review of the sous-étape 20,
     * remark 9): a folder of the user alone in the shared memory (`/dev/shm`, played here by a
     * temporary folder), never one that someone else made or a link.
     */
    @Test
    fun withoutARuntimeFolderTheFilesInClearStayInMemory() {
        val shm = Files.createTempDirectory("notes-shm").toFile()
        val mine = File(shm, "com.klaver.notes-${System.getProperty("user.name")}")
        try {
            val temp = PrivateTemp.forThisProcess(storage.dataDir, emptyMap(), shm)
            assertEquals(mine, temp.directory.parentFile)
            assertFalse(temp.directory.path.startsWith(storage.dataDir.path))
            temp.newFile(".m4a").writeText("x")
            assertEquals(
                "rwx------",
                PosixFilePermissions.toString(Files.getPosixFilePermissions(mine.toPath())),
            )
            temp.clear()
            assertFalse(temp.directory.exists())

            // A folder of this name open to the others, or a link made by someone: not used
            mine.deleteRecursively()
            mine.mkdirs()
            Files.setPosixFilePermissions(
                mine.toPath(),
                PosixFilePermissions.fromString("rwxrwxrwx"),
            )
            val open = PrivateTemp.forThisProcess(storage.dataDir, emptyMap(), shm)
            assertTrue(open.directory.path.startsWith(storage.dataDir.path))
            mine.delete()
            Files.createSymbolicLink(mine.toPath(), storage.dataDir.toPath())
            val link = PrivateTemp.forThisProcess(storage.dataDir, emptyMap(), shm)
            assertFalse(link.directory.path.startsWith(mine.path))
        } finally {
            // The link first: never followed by the deletion
            if (Files.isSymbolicLink(mine.toPath())) Files.delete(mine.toPath())
            shm.deleteRecursively()
        }
    }

    @Test
    fun copyInClearHasASafeName() {
        assertEquals("rapport.pdf", NoteAttachments.safeFileName("rapport.pdf", "x"))
        assertEquals(".._.._etc_passwd", NoteAttachments.safeFileName("../../etc/passwd", "x"))
        assertEquals("x", NoteAttachments.safeFileName("..", "x"))
        assertEquals("x", NoteAttachments.safeFileName("", "x"))
        assertEquals("ab", NoteAttachments.safeFileName("a\u0000b", "x"))
    }

    @Test
    fun aFileIsOpenedFromACopyInClearUnderItsName() =
        kotlinx.coroutines.runBlocking {
            val temp = PrivateTemp(File(dir, "temp"))
            val attachments = NoteAttachments(storage.attachments, storage.database, temp)
            val source = File(dir, "liste.txt").apply { writeText("pain, lait") }
            val file = importer.addFiles(listOf(source)).added.single()
            val opened = mutableListOf<File>()
            assertTrue(
                attachments.open(file) {
                    opened += it
                    true
                }
            )
            val copy = opened.single()
            assertEquals("liste.txt", copy.name)
            assertEquals("pain, lait", copy.readText())
            assertTrue(copy.path.startsWith(temp.directory.path))
            // A file that is not here: nothing is opened
            assertFalse(attachments.open(file.copy(localName = "absent.txt")) { true })
            assertEquals(1, opened.size)
        }
}
