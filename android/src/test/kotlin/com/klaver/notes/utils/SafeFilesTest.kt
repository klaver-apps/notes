package com.klaver.notes.utils

import java.io.File
import java.nio.file.Files
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.model.ZipParameters
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The shared walks of the files of the app never follow a symbolic link (BUG-9-01, BUG-9-02):
 * [deleteRecursivelyNoFollow] deletes a link itself, never its target nor what it holds, whatever
 * the link (to a folder, to a file, broken, in a loop); the copy and the listing leave links out;
 * the extraction of a ZIP never extracts a link nor writes out of its folder.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class SafeFilesTest {

    private lateinit var root: File
    /** Out of the folders deleted: what the links name. */
    private lateinit var outside: File
    private lateinit var work: File

    @Before
    fun setUp() {
        root = Files.createTempDirectory("safe_files_").toFile()
        outside = File(root, "outside").apply { mkdirs() }
        work = File(root, "work").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        // Links first, by File.delete (which never follows them)
        root.walkBottomUp().forEach { file ->
            if (Files.isSymbolicLink(file.toPath())) file.delete()
        }
        root.deleteRecursively()
    }

    /** A folder out of the work folder, holding files and a subfolder: what must stay intact. */
    private fun target(): File =
        File(outside, "attachments").apply {
            mkdirs()
            File(this, "image0.jpg").writeText("photo 0")
            File(this, "image1.jpg").writeText("photo 1")
            File(this, "sub").mkdirs()
            File(this, "sub/file.pdf").writeText("pdf")
        }

    private fun contents(folder: File): Map<String, String> =
        folder
            .walkTopDown()
            .filter { it.isFile }
            .associate { it.toRelativeString(folder) to it.readText() }

    private fun link(link: File, target: File): File {
        link.parentFile!!.mkdirs()
        Files.createSymbolicLink(link.toPath(), target.toPath())
        return link
    }

    @Test
    fun `a link to a folder is deleted itself, never what the folder holds`() {
        val target = target()
        val before = contents(target)
        link(File(work, "a/b/link"), target)
        File(work, "a/file.txt").writeText("work")

        assertTrue(work.deleteRecursivelyNoFollow())

        assertFalse(work.exists())
        assertEquals(before, contents(target))
        // Kotlin's deleteRecursively, for the record, empties the target
        link(File(work, "link"), target)
        work.deleteRecursively()
        assertEquals(emptyMap<String, String>(), contents(target))
    }

    @Test
    fun `a link to a file is deleted itself, never the file`() {
        val file = File(outside, "NotallyDatabase").apply { writeText("notes") }
        link(File(work, "database"), file)

        assertTrue(work.deleteRecursivelyNoFollow())

        assertFalse(work.exists())
        assertEquals("notes", file.readText())
    }

    @Test
    fun `a broken link is deleted`() {
        link(File(work, "broken"), File(outside, "missing"))
        link(File(work, "relative"), File("../../nowhere"))

        assertTrue(work.deleteRecursivelyNoFollow())

        assertFalse(Files.exists(work.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS))
    }

    @Test
    fun `a loop of links is deleted, without looping`() {
        val target = target()
        val before = contents(target)
        // Each one names the other; a third one names the folder that holds it
        link(File(work, "first"), File(work, "second"))
        link(File(work, "second"), File(work, "first"))
        link(File(work, "dir/up"), work)
        link(File(work, "dir/target"), target)

        assertTrue(work.deleteRecursivelyNoFollow())

        assertFalse(work.exists())
        assertEquals(before, contents(target))
    }

    @Test
    fun `the root being a link deletes the link only`() {
        val target = target()
        val before = contents(target)
        val link = link(File(work, "root"), target)

        assertTrue(link.deleteRecursivelyNoFollow())

        assertFalse(Files.exists(link.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS))
        assertEquals(before, contents(target))
        assertTrue(File(root, "missing").deleteRecursivelyNoFollow())
    }

    @Test
    fun `clearing a folder keeps the targets of its links`() {
        val target = target()
        val before = contents(target)
        link(File(work, "link"), target)
        File(work, "dir/file").apply { parentFile!!.mkdirs() }.writeText("x")

        work.clearDirectory()

        assertTrue(work.isDirectory)
        assertEquals(emptyList<String>(), work.list()!!.toList())
        assertEquals(before, contents(target))
    }

    @Test
    fun `the copy and the listing leave the links out`() {
        val target = target()
        File(work, "Images").mkdirs()
        File(work, "Images/a.jpg").writeText("a")
        File(work, "NotallyDatabase").writeText("db")
        link(File(work, "Images/link.jpg"), File(target, "image0.jpg"))
        link(File(work, "folder"), target)
        link(File(work, "up"), work)
        val copy = File(root, "copy")

        work.copyRecursivelyNoFollow(copy)

        assertEquals(
            mapOf("Images/a.jpg" to "a", "NotallyDatabase" to "db"),
            contents(copy),
        )
        assertEquals(
            setOf("work", "Images", "a.jpg", "NotallyDatabase"),
            work.listFilesRecursive().map { it.name }.toSet(),
        )
        assertEquals(
            listOf("a.jpg"),
            work.listFilesRecursive { it.isFile && it.extension == "jpg" }.map { it.name },
        )
    }

    /** A ZIP holding a file, and an entry [linkName] that is a link to [target]. */
    private fun zipWithLink(zip: File, linkName: String, target: File): File {
        val source = File(root, "zip-source").apply { mkdirs() }
        val file = File(source, "note.txt").apply { writeText("note") }
        val link = link(File(source, linkName), target)
        ZipFile(zip).apply {
            addFile(file)
            addFile(
                link,
                ZipParameters().apply {
                    symbolicLinkAction = ZipParameters.SymbolicLinkAction.INCLUDE_LINK_ONLY
                    fileNameInZip = linkName
                },
            )
        }
        link.delete()
        return zip
    }

    @Test
    fun `no link is extracted from a ZIP`() {
        val target = target()
        val zip = zipWithLink(File(root, "links.zip"), "Images", target)
        assertTrue(ZipFile(zip).getFileHeader("Images").isSymbolicLink)
        assertFalse(ZipFile(zip).getFileHeader("note.txt").isSymbolicLink)
        val output = File(work, "extracted").apply { mkdirs() }

        ZipFile(zip).extractAllNoLinks(output)

        assertEquals(listOf("note.txt"), output.list()!!.toList())
        assertThrows(ZipException::class.java) {
            ZipFile(zip).extractEntryNoLinks("Images", output, "image.jpg")
        }
        assertEquals(listOf("note.txt"), output.list()!!.toList())
        assertEquals(
            "note",
            ZipFile(zip).extractEntryNoLinks("note.txt", output, "renamed.txt").readText(),
        )
    }

    @Test
    fun `an entry out of the folder is not extracted`() {
        val zip = File(root, "slip.zip")
        val file = File(root, "evil.txt").apply { writeText("evil") }
        ZipFile(zip).addFile(file, ZipParameters().apply { fileNameInZip = "../escaped.txt" })
        val output = File(work, "extracted").apply { mkdirs() }

        assertThrows(ZipException::class.java) { ZipFile(zip).extractAllNoLinks(output) }
        assertThrows(ZipException::class.java) {
            ZipFile(zip).extractEntryNoLinks("../escaped.txt", output, "../../escaped.txt")
        }

        assertFalse(File(work, "escaped.txt").exists())
        assertFalse(File(root, "escaped.txt").exists())
    }
}
