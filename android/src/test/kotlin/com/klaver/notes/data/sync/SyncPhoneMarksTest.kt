package com.klaver.notes.data.sync

import android.app.Application
import android.os.Environment
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.sync.engine.MemorySyncStore
import com.klaver.notes.shared.sync.engine.Outgoing
import com.klaver.notes.shared.sync.engine.SyncPeerState
import com.klaver.notes.shared.sync.engine.SyncSession
import com.klaver.notes.shared.sync.engine.SyncStore
import com.klaver.notes.test.FakeAndroidKeyStore
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/**
 * The two marks the phone keeps for each paired device since the version 16 of its database
 * ([SyncDevice.sentRevision], [SyncDevice.seenRevision]), over the real database of the app
 * ([AndroidSyncStore]): the two chains of events that were the known limits of the synchronisation
 * until then (`SyncKnownLimitsTest` of `:shared`) lose nothing any more.
 *
 * Each chain is also run with a phone that forgets its marks, as Notes Android did before: the
 * change is then lost, which shows that the marks are what saves it (and that these tests would
 * tell a phone that stops keeping them).
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class SyncPhoneMarksTest {

    private lateinit var application: Application
    private lateinit var file: File
    private lateinit var database: NotesDatabase
    private lateinit var phone: AndroidSyncStore
    private var computer = MemorySyncStore("computer-database-1", ::sha256)
    private lateinit var onPhone: SyncSession
    private lateinit var onComputer: SyncSession
    private val toComputer = ArrayDeque<Outgoing>()
    private val toPhone = ArrayDeque<Outgoing>()

    /** `false`: the phone as it was before the version 16, which kept neither mark. */
    private var keepsMarks = true

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        application = ApplicationProvider.getApplicationContext()
        NotesPreferences.clearInstance()
        NotesDatabase.clearInstance()
        NotesBeingEdited.clear()
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        file = File(application.cacheDir, "sync-phone-marks-test")
        delete()
        open()
    }

    @After
    fun tearDown() {
        NotesBeingEdited.clear()
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        if (database.isOpen) database.close()
        delete()
    }

    private fun delete() {
        file.parentFile?.listFiles { it -> it.name.startsWith(file.name) }?.forEach { it.delete() }
    }

    private fun open() {
        database =
            Room.databaseBuilder(application, NotesDatabase::class.java, file.path)
                .allowMainThreadQueries()
                .build()
                .also { NotesDatabase.postInstance(it) }
        phone = AndroidSyncStore(application, database)
    }

    /** The phone as the session sees it: without its marks when [keepsMarks] is `false`. */
    private fun phoneStore(): SyncStore {
        if (keepsMarks) return phone
        fun SyncPeerState.forgetful() = copy(sentRevision = null, seenRevision = null)
        return object : SyncStore by phone {
            override fun peerState(peer: String) = phone.peerState(peer)?.forgetful()

            override fun putPeerState(peer: String, state: SyncPeerState) =
                phone.putPeerState(peer, state.forgetful())

            override fun sent(peer: String, upTo: Long) = Unit
        }
    }

    /** A new channel: what was on its way is lost. */
    private fun connect() {
        toComputer.clear()
        toPhone.clear()
        phone.prepare()
        onPhone = SyncSession(phoneStore(), PHONE, COMPUTER, { 5_000L })
        onComputer = SyncSession(computer, COMPUTER, PHONE, { 5_000L })
    }

    private fun deliver(queue: ArrayDeque<Outgoing>, session: SyncSession): Boolean {
        val outgoing = queue.removeFirstOrNull() ?: return false
        session.receive(outgoing.text)
        outgoing.bytes?.let(session::receive)
        return true
    }

    private fun synchronise() {
        onPhone.localChanged()
        onComputer.localChanged()
        var steps = 0
        while (true) {
            var moved = false
            while (true) toComputer.addLast(onPhone.nextOutgoing() ?: break).also { moved = true }
            while (deliver(toComputer, onComputer)) moved = true
            while (true) toPhone.addLast(onComputer.nextOutgoing() ?: break).also { moved = true }
            while (deliver(toPhone, onPhone)) moved = true
            if (!moved) break
            check(++steps < 10_000) { "The devices never stop talking" }
        }
        assertNull(onPhone.failure)
        assertNull(onComputer.failure)
    }

    private fun assertSettled() {
        assertTrue("the phone is not settled", onPhone.isSettled)
        assertTrue("the computer is not settled", onComputer.isSettled)
    }

    private val sync
        get() = database.getSyncDao()

    private fun onPhone(id: String): Note? = runBlocking { sync.getNoteBySyncId(id)?.toNote() }

    /** Writes [note] on the phone as the app does: over the note of this identity, or a new one. */
    private fun putOnPhone(id: String, note: Note) = runBlocking {
        val existing = sync.getNoteBySyncId(id)
        val noteId = database.getBaseNoteDao().insert(note.toBaseNote(existing))
        if (existing == null) sync.setNoteSyncId(noteId, id)
    }

    private fun id(number: Int) = "note" + number.toString().padStart(28, '0')

    private val shopping =
        Note(title = "Shopping", body = "Milk\nBread\nEggs", timestamp = 5, modifiedTimestamp = 10)

    /**
     * "Jam" is written on the phone and received by the computer; the file of the database of the
     * phone is then replaced by a copy of before, where "Tea" and a few notes are written, so that
     * its revisions pass those of before. Returns the list on the phone and on the computer once
     * "Butter" is added on the phone.
     */
    private fun anOlderCopyOfThePhone(): Pair<String, String> {
        putOnPhone(id(1), shopping)
        connect()
        synchronise()
        assertSettled()
        database.checkpoint()
        database.close()
        val copy = File(file.parentFile, "copy-of-before-" + file.name)
        file.copyTo(copy, overwrite = true)
        open()
        connect()
        putOnPhone(id(1), shopping.copy(body = "Milk\nBread\nEggs\nJam", modifiedTimestamp = 70))
        val revisionOfBefore = runBlocking { sync.getRevision() }
        synchronise()
        assertEquals("Milk\nBread\nEggs\nJam", computer.note(id(1))?.body)

        // The copy is put back; the user writes (away from the computer) more than before
        database.close()
        NotesDatabase.clearInstance()
        delete()
        copy.copyTo(file, overwrite = true)
        copy.delete()
        open()
        putOnPhone(id(1), shopping.copy(body = "Milk\nBread\nEggs\nTea", modifiedTimestamp = 80))
        for (number in 20..26) putOnPhone(id(number), Note(title = "New $number"))
        assertTrue(runBlocking { sync.getRevision() } > revisionOfBefore)
        connect()
        synchronise()
        assertSettled()

        // The list is changed again on the phone
        val now = onPhone(id(1))!!
        putOnPhone(id(1), now.copy(body = now.body + "\nButter", modifiedTimestamp = 90))
        synchronise()
        assertSettled()
        return onPhone(id(1))!!.body.replace("\n", " ") to
            computer.note(id(1))!!.body.replace("\n", " ")
    }

    @Test
    fun `an older copy of the database of the phone written past its revisions loses nothing`() {
        val (onPhone, onComputer) = anOlderCopyOfThePhone()

        assertEquals(onPhone, onComputer)
        for (word in listOf("Jam", "Tea", "Butter")) assertTrue(onPhone, word in onPhone)
    }

    @Test
    fun `witness - a phone that forgets its marks lost what the computer held`() {
        keepsMarks = false

        val (onPhone, onComputer) = anOlderCopyOfThePhone()

        assertEquals("Milk Bread Eggs Tea Butter", onPhone)
        assertEquals("what the computer held (Jam)", "Milk Bread Eggs Tea Butter", onComputer)
    }

    /**
     * The computer changes two notes; the first one is open in an editor of the phone, which writes
     * the second one ("Coffee") and waits for the first: the message is applied in part when the
     * channel is cut. The data of the computer is put back as it was before, and the second note is
     * changed there ("Tea"). Returns the second note, the same on both devices at the end.
     */
    private fun theComputerPutBackWhileAMessageIsAppliedInPart(): String {
        computer.put(id(1), Note(title = "Open", body = "x"))
        computer.put(id(2), Note(title = "Groceries", body = "Milk"))
        connect()
        synchronise()
        assertSettled()
        val copy = computer.copy()

        computer.put(id(1), Note(title = "Open", body = "x y"))
        computer.put(id(2), Note(title = "Groceries", body = "Milk\nCoffee"))
        val open = runBlocking { sync.getNoteSyncBySyncId(id(1))!!.noteId }
        NotesBeingEdited.begin(open)
        synchronise()
        assertEquals("written on the phone", "Milk\nCoffee", onPhone(id(2))?.body)
        assertEquals("x", onPhone(id(1))?.body)

        // The channel is cut; the computer is put back as it was, the second note changed there
        computer = copy
        copy.put(id(2), Note(title = "Groceries", body = "Milk\nTea"))
        NotesBeingEdited.end(open)
        connect()
        synchronise()
        synchronise()
        assertSettled()
        assertEquals(onPhone(id(2))?.body, computer.note(id(2))?.body)
        return onPhone(id(2))!!.body.replace("\n", " ")
    }

    @Test
    fun `a computer put back while the phone held a message in part loses nothing`() {
        val body = theComputerPutBackWhileAMessageIsAppliedInPart()

        for (word in listOf("Coffee", "Tea")) assertTrue(body, word in body)
    }

    @Test
    fun `witness - a phone that forgets its marks lost what it was alone to hold`() {
        keepsMarks = false

        val body = theComputerPutBackWhileAMessageIsAppliedInPart()

        assertEquals("what the phone alone still held (Coffee)", "Milk Tea", body)
    }

    @Test
    fun `the marks are kept from the first synchronisation after the migration`() {
        // A row of the version 15: no mark yet
        putOnPhone(id(1), shopping)
        runBlocking { sync.putDevice(SyncDevice(COMPUTER, null, 0, 0, null, null)) }
        computer.put(id(2), Note(title = "From the computer"))
        connect()

        synchronise()
        assertSettled()

        val device = runBlocking { sync.getDevice(COMPUTER) }
        assertNotNull(device)
        assertEquals(
            runBlocking { sync.getNoteSyncBySyncId(id(1))!!.revision },
            device!!.sentRevision,
        )
        assertEquals(computer.revision(), device.seenRevision)
        assertEquals(device.receivedRevision, device.seenRevision)
    }

    companion object {
        const val PHONE = "phone000000000000000000000000001"
        const val COMPUTER = "computer000000000000000000000002"

        fun sha256(content: ByteArray): String =
            java.security.MessageDigest.getInstance("SHA-256").digest(content).joinToString("") {
                "%02x".format(it)
            }
    }
}
