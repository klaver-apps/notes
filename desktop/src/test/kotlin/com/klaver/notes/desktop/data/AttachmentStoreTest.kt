package com.klaver.notes.desktop.data

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteAudio
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.MessageDigest
import kotlin.random.Random
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The files of the attachments: encrypted on the disk, named by the notes, known by fingerprint.
 */
class AttachmentStoreTest {
    private val data = TestDataDir("notes-attachments-test")
    private val storage = data.open()
    private val store = storage.attachments
    private val chunk = AttachmentCipher.CHUNK_BYTES

    @After
    fun cleanUp() {
        storage.close()
        data.delete()
    }

    private fun bytes(size: Int, seed: Int = size): ByteArray = Random(seed).nextBytes(size)

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun encrypted(kind: String, name: String) = File(data.dir, "attachments/$kind/$name")

    @Test
    fun contentOfEverySizeComesBackTheSame() {
        val sizes =
            listOf(0, 1, 15, 16, 1000, chunk - 1, chunk, chunk + 1, 2 * chunk, 3 * chunk + 5)
        for (size in sizes) {
            val content = bytes(size)
            val name = "file-$size.bin"
            val added = store.add(AttachmentKind.FILE, name, ByteArrayInputStream(content))

            assertEquals(
                StoredAttachment(AttachmentKind.FILE, name, sha256(content), size.toLong()),
                added,
            )
            assertArrayEquals("size $size", content, store.readBytes(AttachmentKind.FILE, name))
            assertEquals(added, store.info(AttachmentKind.FILE, name))
            // On the disk: the header, the content, 16 bytes for each chunk
            val chunks = maxOf(1, (size + chunk - 1) / chunk)
            assertEquals(
                (AttachmentCipher.HEADER_BYTES + size + chunks * AttachmentCipher.TAG_BYTES)
                    .toLong(),
                encrypted("files", name).length(),
            )
            assertEquals(
                size.toLong(),
                AttachmentCipher.contentLength(encrypted("files", name).length()),
            )
        }
    }

    @Test
    fun knownFingerprints() {
        val empty = store.add(AttachmentKind.IMAGE, "empty", ByteArrayInputStream(ByteArray(0)))
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            empty.sha256,
        )
        val abc = store.add(AttachmentKind.IMAGE, "abc", ByteArrayInputStream("abc".toByteArray()))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", abc.sha256)
        assertEquals(3, abc.size)
    }

    @Test
    fun theContentIsNotInClearOnTheDisk() {
        val text = "Un texte de pièce jointe très reconnaissable. ".repeat(3000)
        store.add(AttachmentKind.FILE, "letter.txt", ByteArrayInputStream(text.toByteArray()))
        assertFalse(containsPlainText(data.dir, "pièce jointe très reconnaissable"))
        // The same content twice: not the same bytes on the disk
        store.add(AttachmentKind.FILE, "copy.txt", ByteArrayInputStream(text.toByteArray()))
        assertFalse(
            encrypted("files", "letter.txt")
                .readBytes()
                .contentEquals(encrypted("files", "copy.txt").readBytes())
        )
    }

    @Test
    fun readingStartsAnywhere() {
        val content = bytes(3 * chunk + 100)
        store.add(AttachmentKind.AUDIO, "memo.m4a", ByteArrayInputStream(content))
        for (start in
            listOf(0, 1, chunk - 1, chunk, 2 * chunk + 7, content.size - 1, content.size)) {
            store.open(AttachmentKind.AUDIO, "memo.m4a").use { input ->
                assertEquals(start.toLong(), input.skip(start.toLong()))
                assertEquals(content.size - start, input.available())
                assertArrayEquals(content.copyOfRange(start, content.size), input.readBytes())
                assertEquals(-1, input.read())
                assertEquals(0, input.skip(10))
            }
        }
        store.open(AttachmentKind.AUDIO, "memo.m4a").use { input ->
            assertEquals(content[0].toInt() and 0xFF, input.read())
            assertEquals(content.size - 1L, input.skip(Long.MAX_VALUE))
        }
    }

    @Test
    fun aDamagedFileIsNotRead() {
        val content = bytes(2 * chunk + 10)
        store.add(AttachmentKind.FILE, "a.bin", ByteArrayInputStream(content))
        val file = encrypted("files", "a.bin")
        val original = file.readBytes()
        val encryptedChunk = chunk + AttachmentCipher.TAG_BYTES
        val header = AttachmentCipher.HEADER_BYTES
        fun unreadable(damaged: ByteArray) {
            file.writeBytes(damaged)
            assertThrows(AttachmentUnreadableException::class.java) {
                store.readBytes(AttachmentKind.FILE, "a.bin")
            }
        }

        // A byte changed in the content, in the salt, in the name of the format
        unreadable(original.copyOf().also { it[header + 100] = (it[header + 100] + 1).toByte() })
        unreadable(original.copyOf().also { it[10] = (it[10] + 1).toByte() })
        unreadable(original.copyOf().also { it[0] = 'X'.code.toByte() })
        // Cut after a whole chunk, in the middle of one, down to nothing
        unreadable(original.copyOf(header + 2 * encryptedChunk))
        unreadable(original.copyOf(header + encryptedChunk))
        unreadable(original.copyOf(original.size - 1))
        unreadable(original.copyOf(header + 5))
        unreadable(ByteArray(0))
        // Two chunks swapped
        val swapped = original.copyOf()
        original.copyInto(swapped, header, header + encryptedChunk, header + 2 * encryptedChunk)
        original.copyInto(swapped, header + encryptedChunk, header, header + encryptedChunk)
        unreadable(swapped)
        // Something added at the end
        unreadable(original + ByteArray(40))

        file.writeBytes(original)
        assertArrayEquals(content, store.readBytes(AttachmentKind.FILE, "a.bin"))
    }

    @Test
    fun anotherKeyDoesNotReadTheFiles() {
        store.add(AttachmentKind.IMAGE, "a.png", ByteArrayInputStream(bytes(500)))
        val otherKey =
            AttachmentStore(File(data.dir, "attachments"), ByteArray(32) { 9 }, storage.database)
        assertThrows(AttachmentUnreadableException::class.java) {
            otherKey.readBytes(AttachmentKind.IMAGE, "a.png")
        }
        // An empty content is checked as well
        store.add(AttachmentKind.IMAGE, "empty", ByteArrayInputStream(ByteArray(0)))
        assertThrows(AttachmentUnreadableException::class.java) {
            otherKey.open(AttachmentKind.IMAGE, "empty").close()
        }
    }

    @Test
    fun filesAreFoundCopiedExportedAndDeleted() {
        val content = bytes(5000)
        val image = store.add(AttachmentKind.IMAGE, "a.png", ByteArrayInputStream(content))
        assertTrue(store.exists(AttachmentKind.IMAGE, "a.png"))
        assertFalse(store.exists(AttachmentKind.FILE, "a.png"))
        assertNull(store.info(AttachmentKind.FILE, "a.png"))
        assertThrows(FileNotFoundException::class.java) { store.open(AttachmentKind.FILE, "a.png") }

        assertEquals(image, store.find(image.sha256))
        assertEquals(image, store.find(image.sha256.uppercase()))
        assertNull(store.find(sha256(bytes(3))))

        // The copy of a note in conflict has its own file
        val copy = store.copy(AttachmentKind.IMAGE, "a.png", "b.png")!!
        assertEquals(image.copy(name = "b.png"), copy)
        assertArrayEquals(content, store.readBytes(AttachmentKind.IMAGE, "b.png"))
        assertNull(store.copy(AttachmentKind.IMAGE, "missing.png", "c.png"))

        val exported = File(data.dir, "exported.png")
        store.export(AttachmentKind.IMAGE, "a.png", exported)
        assertArrayEquals(content, exported.readBytes())
        exported.delete()

        assertTrue(store.delete(AttachmentKind.IMAGE, "a.png"))
        assertFalse(store.delete(AttachmentKind.IMAGE, "a.png"))
        assertFalse(store.exists(AttachmentKind.IMAGE, "a.png"))
        assertEquals(copy, store.find(image.sha256))
        assertEquals(listOf(copy), storage.database.readBlocking { attachments() })

        // A file of the same name replaces the one before
        val replaced = store.add(AttachmentKind.IMAGE, "b.png", ByteArrayInputStream(bytes(10)))
        assertEquals(10, replaced.size)
        assertEquals(replaced, store.info(AttachmentKind.IMAGE, "b.png"))
        // From a file of the computer
        val source = File(data.dir, "source.txt").apply { writeText("from a file") }
        assertEquals(11, store.add(AttachmentKind.FILE, "f.txt", source).size)
        source.delete()
    }

    @Test
    fun namesThatLeadOutOfTheFolderAreRefused() {
        val unsafe =
            listOf(
                "",
                ".",
                "..",
                "../x",
                "a/b",
                "a\\b",
                "/etc/passwd",
                "a\u0000b",
                "x.tmp",
                "é".repeat(150),
            )
        for (name in unsafe) {
            assertFalse(name, AttachmentStore.isSafeName(name))
            assertThrows(name, IllegalArgumentException::class.java) {
                store.add(AttachmentKind.FILE, name, ByteArrayInputStream(ByteArray(1)))
            }
            assertThrows(name, IllegalArgumentException::class.java) {
                store.exists(AttachmentKind.FILE, name)
            }
        }
        assertTrue(AttachmentStore.isSafeName("3f2c1d7e-9a4b-4c1d-8e2f-0123456789ab.jpg"))
        assertTrue(AttachmentStore.isSafeName("Fichier été 2026 (1).pdf"))

        val name = AttachmentStore.newAttachmentName("JPG")
        assertTrue(name.matches(Regex("[0-9a-f-]{36}\\.JPG")))
        assertTrue(AttachmentStore.newAttachmentName().matches(Regex("[0-9a-f-]{36}")))
        assertTrue(AttachmentStore.newAttachmentName(".tar/../x").endsWith(".tarx"))
    }

    @Test
    fun aFileIsReceivedInSeveralTimes() {
        val content = bytes(3 * chunk + 1234)
        val fingerprint = sha256(content)

        // A first part, then the channel is lost
        store.receive(fingerprint).use { incoming ->
            assertEquals(0, incoming.offset)
            incoming.write(content, 0, 2 * chunk + 500)
            assertEquals(2 * chunk + 500L, incoming.length)
        }
        assertFalse(containsPlainText(data.dir, String(content, 0, 64, Charsets.ISO_8859_1)))
        assertNull(store.find(fingerprint))

        // What is kept is whole chunks: the rest is asked for again
        val stored =
            store.receive(fingerprint.uppercase()).use { incoming ->
                assertEquals(2L * chunk, incoming.offset)
                val from = incoming.offset.toInt()
                incoming.write(content, from, 1000)
                incoming.write(content, from + 1000, content.size - from - 1000)
                incoming.finish(AttachmentKind.IMAGE, "received.jpg")
            }

        assertEquals(
            StoredAttachment(
                AttachmentKind.IMAGE,
                "received.jpg",
                fingerprint,
                content.size.toLong(),
            ),
            stored,
        )
        assertArrayEquals(content, store.readBytes(AttachmentKind.IMAGE, "received.jpg"))
        assertEquals(stored, store.find(fingerprint))
        assertTrue(File(data.dir, "attachments/partial").list()!!.isEmpty())
    }

    @Test
    fun contentOfAnotherFingerprintThanAnnouncedIsDropped() {
        val content = bytes(1000)
        val announced = sha256(bytes(1000, seed = 2))
        store.receive(announced).use { incoming ->
            incoming.write(content)
            assertThrows(IOException::class.java) { incoming.finish(AttachmentKind.FILE, "x.bin") }
        }
        assertFalse(store.exists(AttachmentKind.FILE, "x.bin"))
        assertTrue(File(data.dir, "attachments/partial").list()!!.isEmpty())
        assertThrows(IllegalArgumentException::class.java) { store.receive("../../x") }

        // A part that can't be read any more is started again
        val partial = File(data.dir, "attachments/partial/$announced")
        partial.writeText("not an encrypted file")
        store.receive(announced).use { assertEquals(0, it.offset) }
    }

    @Test
    fun filesNoNoteNamesAreDeletedOnceOld() {
        fun add(kind: AttachmentKind, name: String) =
            store.add(kind, name, ByteArrayInputStream(bytes(100)))
        add(AttachmentKind.IMAGE, "used.png")
        add(AttachmentKind.FILE, "used-in-the-bin.pdf")
        add(AttachmentKind.AUDIO, "used-hidden.m4a")
        add(AttachmentKind.IMAGE, "unused.png")
        add(AttachmentKind.FILE, "used.png") // The name of an image, among the files
        store.receive(sha256(bytes(7))).use { it.write(bytes(7)) }
        File(data.dir, "attachments/images/left.png.tmp").writeText("left by a crash")
        storage.database.writeBlocking {
            createNote(Note(images = listOf(NoteFile("used.png"))))
            createNote(
                Note(folder = NoteFolder.DELETED, files = listOf(NoteFile("used-in-the-bin.pdf")))
            )
            createNote(Note(hidden = true, audios = listOf(NoteAudio("used-hidden.m4a"))))
        }
        val now = System.currentTimeMillis()

        // Just written: kept (a note being edited may not be saved yet)
        assertEquals(0, store.deleteUnused(now = now))
        assertTrue(store.exists(AttachmentKind.IMAGE, "unused.png"))

        assertEquals(
            4,
            store.deleteUnused(now = now + AttachmentStore.UNUSED_AFTER_MILLIS + 60_000),
        )

        assertFalse(store.exists(AttachmentKind.IMAGE, "unused.png"))
        assertFalse(store.exists(AttachmentKind.FILE, "used.png"))
        assertTrue(store.exists(AttachmentKind.IMAGE, "used.png"))
        assertTrue(store.exists(AttachmentKind.FILE, "used-in-the-bin.pdf"))
        assertTrue(store.exists(AttachmentKind.AUDIO, "used-hidden.m4a"))
        assertEquals(3, storage.database.readBlocking { attachments() }.size)
        assertNotNull(store.info(AttachmentKind.IMAGE, "used.png"))
        assertTrue(File(data.dir, "attachments/partial").list()!!.isEmpty())
        assertFalse(File(data.dir, "attachments/images/left.png.tmp").exists())
    }

    @Test
    fun theFingerprintOfAFileWithoutItsRowIsComputed() {
        val content = bytes(chunk + 10)
        val added = store.add(AttachmentKind.FILE, "a.bin", ByteArrayInputStream(content))
        storage.database.writeBlocking { removeAttachment(AttachmentKind.FILE, "a.bin") }
        assertEquals(added, store.info(AttachmentKind.FILE, "a.bin"))
        assertEquals(
            added,
            storage.database.readBlocking { attachment(AttachmentKind.FILE, "a.bin") },
        )
    }
}
