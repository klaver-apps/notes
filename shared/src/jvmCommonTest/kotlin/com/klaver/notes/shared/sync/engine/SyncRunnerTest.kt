package com.klaver.notes.shared.sync.engine

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.shared.transport.SyncConnection
import com.klaver.notes.shared.transport.TwoDevices
import com.klaver.notes.shared.transport.await
import com.klaver.notes.shared.transport.twoDevices
import java.security.MessageDigest
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

fun sha256(content: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(it) }

/**
 * Two devices in memory that synchronise through the real channel (TLS on the loopback interface):
 * the session, its two threads on each side, and the frames of text and of bytes.
 */
class SyncRunnerTest {

    private class Side(
        val store: MemorySyncStore,
        val runner: SyncRunner,
        val told: LinkedBlockingQueue<SyncProgress>,
    ) {
        val ended = LinkedBlockingQueue<SyncEnd>()

        fun start() {
            thread(isDaemon = true) { ended += runner.run() }
        }
    }

    private fun side(store: MemorySyncStore, connection: SyncConnection, local: String): Side {
        val told = LinkedBlockingQueue<SyncProgress>()
        return Side(
            store,
            SyncRunner(
                connection,
                SyncSession(store, local, connection.peer.id, System::currentTimeMillis),
                onProgress = { told += it },
            ),
            told,
        )
    }

    private fun connected(
        devices: TwoDevices,
        phoneStore: MemorySyncStore = MemorySyncStore("phone-db", ::sha256),
        computerStore: MemorySyncStore = MemorySyncStore("computer-db", ::sha256),
    ): Pair<Side, Side> {
        val onPhone = devices.client.connect(devices.computerOnPhone, devices.address)
        val onComputer = devices.events.connected.await()
        val phone = side(phoneStore, onPhone, devices.phone.id)
        val computer = side(computerStore, onComputer, devices.computer.id)
        phone.start()
        computer.start()
        return phone to computer
    }

    @Test
    fun notesAndFilesGoBothWaysOnTheRealChannel() = twoDevices { devices ->
        devices.pair()
        val phoneStore = MemorySyncStore("phone-db", ::sha256)
        val computerStore = MemorySyncStore("computer-db", ::sha256)
        // Larger than the frames of the channel are cut in, and than what waits in memory
        val photo = ByteArray(3_000_000) { (it * 31 + it / 7).toByte() }
        val recording = ByteArray(1_200_000) { (it * 13).toByte() }
        phoneStore.addAttachment(AttachmentKind.IMAGE, "photo.jpg", photo)
        computerStore.addAttachment(AttachmentKind.AUDIO, "voice.m4a", recording)
        phoneStore.put(noteId(1), Note(title = "Photo", images = listOf(NoteFile("photo.jpg"))))
        repeat(120) {
            phoneStore.put(noteId(100 + it), Note(title = "Note $it", body = "Text $it"))
        }
        computerStore.put(
            noteId(2),
            Note(
                title = "Voice",
                audios = listOf(com.klaver.notes.shared.model.NoteAudio("voice.m4a")),
            ),
        )

        val (phone, computer) = connected(devices, phoneStore, computerStore)
        assertTrue(phone.runner.awaitSettled(20_000), "the phone is not settled")
        assertTrue(computer.runner.awaitSettled(20_000), "the computer is not settled")

        assertEquals(phoneStore.notes, computerStore.notes)
        assertEquals(122, computerStore.notes.size)
        assertContentEquals(photo, computerStore.attachment(AttachmentKind.IMAGE, "photo.jpg"))
        assertContentEquals(recording, phoneStore.attachment(AttachmentKind.AUDIO, "voice.m4a"))
        assertNotNull(phoneStore.peerState(devices.computer.id)?.lastSyncTimestamp)

        // A change made while the channel is open leaves at once
        computerStore.put(noteId(2), Note(title = "Voice", body = "typed on the computer"))
        computer.runner.localChanged()
        assertTrue(computer.runner.awaitSettled(10_000))
        assertTrue(phone.runner.awaitSettled(10_000))
        assertEquals("typed on the computer", phoneStore.note(noteId(2))?.body)

        // Closed by one device: both sessions end, nothing went wrong
        phone.runner.close()
        assertTrue(phone.ended.await().isClean)
        assertTrue(computer.ended.await().isClean)
        assertFalse(phone.runner.awaitSettled(100))
    }

    @Test
    fun aFileOnItsWayTellsHowFarItIs() = twoDevices { devices ->
        devices.pair()
        val phoneStore = MemorySyncStore("phone-db", ::sha256)
        val film = ByteArray(5_000_000) { (it * 17).toByte() }
        phoneStore.addAttachment(AttachmentKind.FILE, "film.bin", film)
        phoneStore.put(noteId(1), Note(title = "Film", files = listOf(NoteFile("film.bin"))))

        val (phone, computer) = connected(devices, phoneStore)
        assertTrue(phone.runner.awaitSettled(20_000), "the phone is not settled")
        assertTrue(computer.runner.awaitSettled(20_000), "the computer is not settled")

        for (side in listOf(phone, computer)) {
            val told = side.told.toList()
            val percents = told.mapNotNull { it.filePercent }
            // A piece of 256 Kio is 5 % of the file: told all along, never backwards
            assertTrue(percents.distinct().size >= 10, "$percents")
            assertEquals(percents.sorted(), percents)
            assertTrue(told.filter { it.filePercent != null }.all { it.transferringFiles })
            assertNull(told.last().filePercent)
            assertTrue(told.last().settled)
        }
    }

    @Test
    fun channelClosedWhileAFileIsOnItsWayEndsBothSessions() = twoDevices { devices ->
        devices.pair()
        val phoneStore = MemorySyncStore("phone-db", ::sha256)
        val computerStore = MemorySyncStore("computer-db", ::sha256)
        val film = ByteArray(6_000_000) { (it * 17).toByte() }
        phoneStore.addAttachment(AttachmentKind.FILE, "film.bin", film)
        phoneStore.put(noteId(1), Note(title = "Film", files = listOf(NoteFile("film.bin"))))

        val (phone, computer) = connected(devices, phoneStore, computerStore)
        // The note is there, its file is still coming: the computer is cut off
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (computerStore.note(noteId(1)) == null && System.nanoTime() < deadline) {
            Thread.sleep(5)
        }
        devices.server.stop()
        phone.ended.await()
        computer.ended.await()
        assertNotNull(computerStore.note(noteId(1)))
    }
}
